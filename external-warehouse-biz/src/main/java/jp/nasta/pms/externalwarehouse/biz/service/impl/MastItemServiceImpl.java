package jp.nasta.pms.externalwarehouse.biz.service.impl;

import jp.nasta.pms.common.biz.domain.entity.MastItemEntity;
import jp.nasta.pms.common.constant.Constants;
import jp.nasta.pms.common.core.domain.ImportFileErrorVo;
import jp.nasta.pms.common.exception.ServiceException;
import jp.nasta.pms.common.utils.MessageUtils;
import jp.nasta.pms.common.utils.SecurityUtils;
import jp.nasta.pms.common.utils.file.FileUtils;
import jp.nasta.pms.externalwarehouse.biz.constants.BizConstants;
import jp.nasta.pms.externalwarehouse.biz.domain.bo.MastItemSearchBo;
import jp.nasta.pms.externalwarehouse.biz.domain.vo.MastItemVo;
import jp.nasta.pms.externalwarehouse.biz.mapper.MastItemMapper;
import jp.nasta.pms.externalwarehouse.biz.service.IMastItemService;
import jp.nasta.pms.externalwarehouse.biz.util.CsvValidateUtil;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.bytedeco.javacpp.BytePointer;
import org.bytedeco.javacpp.Loader;
import org.bytedeco.leptonica.PIX;
import org.bytedeco.tesseract.TessBaseAPI;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.Charset;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.bytedeco.leptonica.global.leptonica.pixDestroy;
import static org.bytedeco.leptonica.global.leptonica.pixReadMem;

/**
 * 品目マスタ Service業務処理
 *
 * @author nextosd
 */
@Service
public class MastItemServiceImpl implements IMastItemService {

    private static final Logger log = LoggerFactory.getLogger(MastItemServiceImpl.class);

    /**
     * 取込プログラムID
     */
    private static final String PG_ID = "N008";

    /** 納品書読み取りは同時に1件。辞書は初回だけメモリへ載せる */
    private final Object deliveryNoteLock = new Object();

    private TessBaseAPI deliveryNoteReader;

    /**
     * CSVヘッダー：品目コード
     */
    private static final String CSV_HEADER_ITEM_CODE = "品目コード";

    /**
     * CSVヘッダー：品目名
     */
    private static final String CSV_HEADER_ITEM_NAME = "品目名";

    /**
     * CSVヘッダー：品目名カナ
     */
    private static final String CSV_HEADER_PRPRKN = "品目名カナ";

    /**
     * CSVヘッダー：品名（伝票用）
     */
    private static final String CSV_HEADER_PRPRKJ = "品名（伝票用）";

    /**
     * CSVヘッダー：規格
     */
    private static final String CSV_HEADER_PRKKU = "規格";

    /**
     * CSVヘッダー：品目区分
     */
    private static final String CSV_HEADER_PRHNMX = "品目区分";

    /**
     * CSVヘッダー：備考
     */
    private static final String CSV_HEADER_PRBIKO = "備考";

    @Autowired
    private MastItemMapper mastItemMapper;

    /**
     * 品目コードで品目マスタを検索
     *
     * @param itemCode 品目コード
     * @return 品目マスタ
     */
    @Override
    public MastItemVo selectByItemCode(String itemCode) {
        return mastItemMapper.selectByItemCode(itemCode);
    }

    /**
     * 品目マスタを検索リスト
     *
     * @param mastItemSearchBo 検索パラメータ対象
     * @return 品目マスタリスト
     */
    @Override
    public List<MastItemVo> selectList(MastItemSearchBo mastItemSearchBo) {
        return mastItemMapper.selectList(mastItemSearchBo);
    }

    /**
     * 品目情報を取り込む
     *
     * CSV項目：品目コード, 品目名, 品目名カナ, 品名（伝票用）, 規格, 品目区分, 備考
     *
     * @param csvFile CSVファイル
     * @return エラー情報のリスト
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<ImportFileErrorVo> importCsvData(MultipartFile csvFile) {
        List<ImportFileErrorVo> errorInfoList = new ArrayList<>();
        String fileName = csvFile.getOriginalFilename();

        // 拡張子チェック
        if (fileName == null || !fileName.toLowerCase().endsWith(".csv")) {
            throw new ServiceException(MessageUtils.message("E0009", "CSV"));
        }

        // ファイル名チェック
        if (!fileName.startsWith("item")) {
            throw new ServiceException(MessageUtils.message("E0027", "item", "item", fileName));
        }

        // ファイルサイズチェック
        if (csvFile.getSize() > BizConstants.NUMBER_10 * BizConstants.NUMBER_1024 * BizConstants.NUMBER_1024) {
            throw new ServiceException(MessageUtils.message("E0024", "10MB"));
        }
        if (csvFile.getSize() == 0) {
            throw new ServiceException(MessageUtils.message("E0025", fileName));
        }

        // 文字コード判定
        String charsetName;
        if (FileUtils.hasUtf8(csvFile)) {
            charsetName = Constants.UTF8;
        } else if (FileUtils.hasShiftJIS(csvFile)) {
            charsetName = Constants.SHIFT_JIS;
        } else {
            throw new ServiceException(MessageUtils.message("E0026", fileName, Constants.SHIFT_JIS + "/" + Constants.UTF8));
        }

        List<MastItemEntity> importList = new ArrayList<>();
        // 同一ファイル内の品目コード重複チェック用
        Set<String> fileCodeSet = new HashSet<>();

        try (Reader fileReader = new InputStreamReader(csvFile.getInputStream(), Charset.forName(charsetName));
             CSVParser csvParser = new CSVParser(fileReader, CSVFormat.DEFAULT.builder()
                     .setDelimiter(Constants.COMMA)
                     .setQuote('\"')
                     .setIgnoreSurroundingSpaces(true)
                     .setIgnoreEmptyLines(false)
                     .build())) {

            List<CSVRecord> csvRecords = csvParser.getRecords();
            if (CollectionUtils.isEmpty(csvRecords) || csvRecords.size() <= 1) {
                throw new ServiceException(MessageUtils.message("E0025", fileName));
            }

            // ヘッダー項目の位置を取得する
            Map<String, Integer> headerIndexMap = new HashMap<>();
            CSVRecord headerRecord = csvRecords.get(0);
            for (int index = 0; index < headerRecord.size(); index++) {
                headerIndexMap.put(headerRecord.get(index).replace("\uFEFF", "").trim(), index);
            }

            if (!headerIndexMap.containsKey(CSV_HEADER_ITEM_CODE)
                    || !headerIndexMap.containsKey(CSV_HEADER_ITEM_NAME)) {
                throw new ServiceException(MessageUtils.message("E0026", fileName,
                        CSV_HEADER_ITEM_CODE + "," + CSV_HEADER_ITEM_NAME));
            }

            for (CSVRecord record : csvRecords) {
                long csvRowLine = record.getRecordNumber();
                // 1行目はヘッダーのためスキップする
                if (csvRowLine <= 1) {
                    continue;
                }

                String rowLine = String.valueOf(csvRowLine);
                String itemCode = getCsvValue(record, headerIndexMap, CSV_HEADER_ITEM_CODE);
                String itemName = getCsvValue(record, headerIndexMap, CSV_HEADER_ITEM_NAME);
                String prprkn = getCsvValue(record, headerIndexMap, CSV_HEADER_PRPRKN);
                String prprkj = getCsvValue(record, headerIndexMap, CSV_HEADER_PRPRKJ);
                String prkku = getCsvValue(record, headerIndexMap, CSV_HEADER_PRKKU);
                String prhnmx = getCsvValue(record, headerIndexMap, CSV_HEADER_PRHNMX);
                String prbiko = getCsvValue(record, headerIndexMap, CSV_HEADER_PRBIKO);

                // 空行はスキップする
                if (itemCode.isEmpty() && itemName.isEmpty()) {
                    continue;
                }

                boolean rowError = false;
                if (itemCode.isEmpty()) {
                    CsvValidateUtil.makeErrorInfo(fileName, rowLine,
                            MessageUtils.message("E0003", "品目コード"), errorInfoList);
                    rowError = true;
                }
                if (itemName.isEmpty()) {
                    CsvValidateUtil.makeErrorInfo(fileName, rowLine,
                            MessageUtils.message("E0003", "品目名"), errorInfoList);
                    rowError = true;
                }
                if (!itemCode.isEmpty() && !fileCodeSet.add(itemCode)) {
                    CsvValidateUtil.makeErrorInfo(fileName, rowLine,
                            MessageUtils.message("E0012", "品目コード"), errorInfoList);
                    rowError = true;
                }

                if (rowError) {
                    continue;
                }

                MastItemEntity entity = new MastItemEntity();
                entity.setItemCode(itemCode);
                entity.setItemName(itemName);
                entity.setPrprkn(emptyToNull(prprkn));
                entity.setPrprkj(emptyToNull(prprkj));
                entity.setPrkku(emptyToNull(prkku));
                entity.setPrhnmx(emptyToNull(prhnmx));
                entity.setPrbiko(emptyToNull(prbiko));
                importList.add(entity);
            }
        } catch (IOException e) {
            throw new ServiceException(MessageUtils.message("I0004"));
        }

        // エラーが1件でもある場合は登録しない
        if (!errorInfoList.isEmpty()) {
            return errorInfoList;
        }

        Date now = new Date();
        String username = SecurityUtils.getLoginUser().getUsername();
        for (MastItemEntity entity : importList) {
            MastItemVo existItem = mastItemMapper.selectByItemCode(entity.getItemCode());
            if (existItem == null) {
                entity.setVersion(1);
                entity.setCreateTime(now);
                entity.setCreateBy(username);
                entity.setCreatePgId(PG_ID);
            }
            entity.setUpdateTime(now);
            entity.setUpdateBy(username);
            entity.setUpdatePgId(PG_ID);

            if (existItem == null) {
                mastItemMapper.insert(entity);
            } else {
                mastItemMapper.update(entity);
            }
        }
        return errorInfoList;
    }

    /**
     * 枠で切り出した画像を読み、折返しも同じ1行につなぐ。
     */
    @Override
    public String readDeliveryNote(byte[] image) {
        if (image == null || image.length == 0) {
            throw new ServiceException("画像がありません");
        }
        synchronized (deliveryNoteLock) {
            TessBaseAPI reader = deliveryNoteReader();
            BytePointer data = new BytePointer(image);
            PIX pix = null;
            BytePointer text = null;
            try {
                pix = pixReadMem(data, image.length);
                if (pix == null || pix.isNull()) {
                    throw new ServiceException("画像を読み取れませんでした");
                }
                reader.SetImage(pix);
                text = reader.GetUTF8Text();
                String raw = text == null || text.isNull() ? "" : text.getString();
                return joinDeliveryNoteRow(raw);
            } finally {
                if (text != null && !text.isNull()) {
                    text.deallocate();
                }
                if (pix != null && !pix.isNull()) {
                    pixDestroy(pix);
                }
                data.deallocate();
                reader.Clear();
            }
        }
    }

    /** 辞書をサーバーの一時領域へ置き、読み取りエンジンを一度だけ開く */
    private TessBaseAPI deliveryNoteReader() {
        if (deliveryNoteReader != null) {
            return deliveryNoteReader;
        }
        try {
            Path root = Path.of(System.getProperty("java.io.tmpdir"), "pms-ocr");
            Path dataDir = root.resolve("tessdata");
            Files.createDirectories(dataDir);
            copyTessdata("tessdata/eng.traineddata", dataDir.resolve("eng.traineddata"));
            copyTessdata("tessdata/jpn.traineddata", dataDir.resolve("jpn.traineddata"));
            loadOcrNativeLibraries();
            TessBaseAPI api = new TessBaseAPI();
            // 渡すのは辞書ファイルがある tessdata ディレクトリ
            if (api.Init(dataDir.toString(), "jpn+eng") != 0) {
                api.close();
                throw new ServiceException("納品書の読み取りを開始できません");
            }
            // 枠の中は1つの塊。行が折れていても続きとして読む
            api.SetPageSegMode(6);
            deliveryNoteReader = api;
            return api;
        } catch (ServiceException exception) {
            throw exception;
        } catch (Throwable exception) {
            log.error("納品書の読み取りを開始できません", exception);
            throw new ServiceException("納品書の読み取りを開始できません。" + exception.getMessage());
        }
    }

    /**
     * 起動 jar の内側にある認識ライブラリを一時領域へ出してから読む。
     * システムのライブラリパスには置かない。
     */
    private void loadOcrNativeLibraries() throws IOException, ReflectiveOperationException {
        String platform = ocrPlatform();
        Path dir = Path.of(System.getProperty("java.io.tmpdir"), "pms-ocr", "lib");
        Files.createDirectories(dir);
        // クラスを使う前に、ライブラリ本体を読み込む。後からシステムパスを探しに行かない
        for (String[] item : ocrNativeLibraries(platform)) {
            String resource = item[1];
            Path file = dir.resolve(resource.substring(resource.lastIndexOf('/') + 1));
            copyTessdata(resource, file);
            try {
                System.load(file.toAbsolutePath().toString());
            } catch (UnsatisfiedLinkError error) {
                String message = error.getMessage() == null ? "" : error.getMessage();
                if (!message.contains("already loaded")) {
                    throw error;
                }
            }
            markOcrLibraryLoaded(item[0], file);
        }
    }

    /** 読み込み済みにして、起動時の自動探索を止める */
    @SuppressWarnings("unchecked")
    private void markOcrLibraryLoaded(String key, Path file) throws ReflectiveOperationException {
        Field field = Loader.class.getDeclaredField("loadedLibraries");
        field.setAccessible(true);
        Map<String, String> loaded = (Map<String, String>) field.get(null);
        loaded.put(key, file.toAbsolutePath().toString());
    }

    /** いま動いているサーバー向けの認識ライブラリ名 */
    private String ocrPlatform() {
        String arch = System.getProperty("os.arch", "");
        boolean arm = arch.contains("aarch64") || arch.contains("arm64");
        String os = System.getProperty("os.name", "").toLowerCase();
        if (os.contains("mac")) {
            return arm ? "macosx-arm64" : "macosx-x86_64";
        }
        return arm ? "linux-arm64" : "linux-x86_64";
    }

    /** 依存の順。名前は認識エンジンが探すキー、パスは同梱ファイル */
    private String[][] ocrNativeLibraries(String platform) {
        if (platform.startsWith("macosx")) {
            return new String[][] {
                    {"leptonica@.6", "org/bytedeco/leptonica/" + platform + "/libleptonica.6.dylib"},
                    {"jnileptonica", "org/bytedeco/leptonica/" + platform + "/libjnileptonica.dylib"},
                    {"tesseract@.5.3.1", "org/bytedeco/tesseract/" + platform + "/libtesseract.5.3.1.dylib"},
                    {"jnitesseract", "org/bytedeco/tesseract/" + platform + "/libjnitesseract.dylib"}
            };
        }
        return new String[][] {
                {"gomp@.1", "org/bytedeco/leptonica/" + platform + "/libgomp.so.1"},
                {"leptonica@.6", "org/bytedeco/leptonica/" + platform + "/libleptonica.so.6"},
                {"jnileptonica", "org/bytedeco/leptonica/" + platform + "/libjnileptonica.so"},
                {"tesseract@.5.3.1", "org/bytedeco/tesseract/" + platform + "/libtesseract.so.5.3.1"},
                {"jnitesseract", "org/bytedeco/tesseract/" + platform + "/libjnitesseract.so"}
        };
    }

    /** クラスパスのファイルをコピーする。同じサイズなら書き直さない */
    private void copyTessdata(String resource, Path target) throws IOException {
        try (InputStream input = getClass().getClassLoader().getResourceAsStream(resource)) {
            if (input == null) {
                throw new ServiceException("納品書の読み取り辞書がありません");
            }
            byte[] bytes = input.readAllBytes();
            if (Files.exists(target) && Files.size(target) == bytes.length) {
                return;
            }
            Files.write(target, bytes);
        }
    }

    /** 読み取った複数行を、同じ1行の続きとしてつなぐ */
    private String joinDeliveryNoteRow(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        for (String line : text.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            boolean japanese = trimmed.codePoints().anyMatch(this::isJapanese);
            if (japanese) {
                parts.add(trimmed.replaceAll("[ \\t]+", " ").trim());
            } else {
                parts.add(trimmed.replaceAll("\\s+", ""));
            }
        }
        return String.join(" ", parts);
    }

    private boolean isJapanese(int codePoint) {
        return (codePoint >= 0x3040 && codePoint <= 0x30ff) || (codePoint >= 0x3400 && codePoint <= 0x9fff);
    }

    /**
     * CSVレコードから対象項目の値を取得する
     *
     * @param record          CSVレコード
     * @param headerIndexMap  ヘッダー位置
     * @param headerName      項目名
     * @return 項目値
     */
    private String getCsvValue(CSVRecord record, Map<String, Integer> headerIndexMap, String headerName) {
        Integer index = headerIndexMap.get(headerName);
        if (index == null || index < 0 || index >= record.size()) {
            return "";
        }
        return record.get(index).trim();
    }

    /**
     * 空文字をNULLに変換する
     *
     * @param value 値
     * @return 変換後の値
     */
    private String emptyToNull(String value) {
        return value == null || value.isEmpty() ? null : value;
    }
}
