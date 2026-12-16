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
import org.bytedeco.leptonica.BOX;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.bytedeco.leptonica.global.leptonica.boxCreate;
import static org.bytedeco.leptonica.global.leptonica.boxDestroy;
import static org.bytedeco.leptonica.global.leptonica.pixClipRectangle;
import static org.bytedeco.leptonica.global.leptonica.pixDestroy;
import static org.bytedeco.leptonica.global.leptonica.pixGetHeight;
import static org.bytedeco.leptonica.global.leptonica.pixGetWidth;
import static org.bytedeco.leptonica.global.leptonica.pixReadMem;
import static org.bytedeco.leptonica.global.leptonica.pixRotate90;
import static org.bytedeco.leptonica.global.leptonica.pixScale;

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

    /** 品名・品番欄の括弧内。例: （MB3002P-706-00） */
    private static final Pattern PRODUCT_CODE_IN_PARENS = Pattern.compile("[（(]\\s*([^）)]+?)\\s*[）)]");

    /** 括弧が無い納品書向け。MB1AMN のように数字が1桁の品目コードも含む */
    private static final Pattern PRODUCT_CODE_PLAIN = Pattern.compile(
            "(?<![A-Za-z0-9])[A-Za-z]{1,6}\\s*(?:[0-9]{2,6}\\s*[A-Za-z]{0,6}|[0-9]\\s*[A-Za-z]{1,6})(?:\\s*-\\s*[A-Za-z]{1,2})?(?:\\s*-\\s*[0-9]{1,4})+");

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
    public String readDeliveryNote(byte[] image, boolean multiRow) {
        if (image == null || image.length == 0) {
            throw new ServiceException("画像がありません");
        }
        synchronized (deliveryNoteLock) {
            TessBaseAPI reader = deliveryNoteReader();
            BytePointer data = new BytePointer(image);
            PIX pix = null;
            try {
                pix = pixReadMem(data, image.length);
                if (pix == null || pix.isNull()) {
                    throw new ServiceException("画像を読み取れませんでした");
                }
                reader.SetPageSegMode(6);
                return multiRow ? readMultiRow(reader, pix) : readDeliveryNotePix(reader, pix, false);
            } finally {
                if (pix != null && !pix.isNull()) {
                    pixDestroy(pix);
                }
                data.deallocate();
                reader.Clear();
            }
        }
    }

    /**
     * 画面では横に見えても、カメラの生データが縦のことがある。
     * そのまま読んで品目コードが無いときだけ、左右と上下を回して読み直す。
     */
    private String readMultiRow(TessBaseAPI reader, PIX pix) {
        String found = readUpright(reader, pix);
        if (!found.isEmpty()) {
            return found;
        }
        for (int turn : new int[] {1, -1}) {
            PIX rotated = pixRotate90(pix, turn);
            if (rotated == null || rotated.isNull()) {
                continue;
            }
            try {
                found = preferMoreCodes(found, readUpright(reader, rotated));
            } finally {
                pixDestroy(rotated);
            }
        }
        if (!found.isEmpty()) {
            return found;
        }
        PIX turned = pixRotate90(pix, 1);
        if (turned == null || turned.isNull()) {
            return found;
        }
        PIX upsideDown = null;
        try {
            upsideDown = pixRotate90(turned, 1);
            if (upsideDown == null || upsideDown.isNull()) {
                return found;
            }
            return readUpright(reader, upsideDown);
        } finally {
            if (upsideDown != null && !upsideDown.isNull()) {
                pixDestroy(upsideDown);
            }
            pixDestroy(turned);
        }
    }

    /** ページ、表、品目コードの列を読み、欠けた先頭行を残して多い方を返す */
    private String readUpright(TessBaseAPI reader, PIX pix) {
        String found = readDeliveryNotePix(reader, pix, true);
        found = preferMoreCodes(found, readClip(reader, clipTableBand(pix)));
        found = preferMoreCodes(found, readCodeColumn(reader, pix));
        return found;
    }

    /**
     * 表や列の切り出しは、上の行が枠の外に出て先頭が欠ける。
     * 切り出しの先頭が元の結果の途中なら、その手前の行を戻してから多い方を採用する。
     */
    private String preferMoreCodes(String current, String next) {
        List<String> base = codeLines(current);
        List<String> extra = codeLines(next);
        if (extra.isEmpty()) {
            return String.join("\n", base);
        }
        if (base.isEmpty()) {
            return String.join("\n", extra);
        }
        int align = base.indexOf(extra.get(0));
        if (align > 0) {
            List<String> merged = new ArrayList<>(base.subList(0, align));
            merged.addAll(extra);
            return String.join("\n", merged);
        }
        return extra.size() > base.size() ? String.join("\n", extra) : String.join("\n", base);
    }

    private List<String> codeLines(String codes) {
        List<String> lines = new ArrayList<>();
        if (codes == null || codes.isEmpty()) {
            return lines;
        }
        for (String line : codes.split("\\R")) {
            String trimmed = line.trim();
            if (!trimmed.isEmpty()) {
                lines.add(trimmed);
            }
        }
        return lines;
    }

    private String readClip(TessBaseAPI reader, PIX clip) {
        if (clip == null || clip.isNull()) {
            return "";
        }
        try {
            return readDeliveryNotePix(reader, clip, true);
        } finally {
            pixDestroy(clip);
        }
    }

    /** 品目コードが並ぶ列を拡大して読む */
    private String readCodeColumn(TessBaseAPI reader, PIX pix) {
        PIX clip = clipCodeColumn(pix);
        if (clip == null || clip.isNull()) {
            return "";
        }
        PIX scaled = pixScale(clip, 2, 2);
        try {
            if (scaled == null || scaled.isNull()) {
                return readDeliveryNotePix(reader, clip, true);
            }
            return readDeliveryNotePix(reader, scaled, true);
        } finally {
            if (scaled != null && !scaled.isNull()) {
                pixDestroy(scaled);
            }
            pixDestroy(clip);
        }
    }

    /** 納品書の表が入りやすい、横長の中央付近を切り出す */
    private PIX clipTableBand(PIX pix) {
        int width = pixGetWidth(pix);
        int height = pixGetHeight(pix);
        if (width < 40 || height < 40) {
            return null;
        }
        int x = width * 2 / 100;
        // 先頭行が上にある納品書でも切らない
        int y = height * 18 / 100;
        int bandWidth = width * 96 / 100;
        int bandHeight = height * 44 / 100;
        BOX box = boxCreate(x, y, bandWidth, bandHeight);
        try {
            return pixClipRectangle(pix, box, (BOX) null);
        } finally {
            boxDestroy(box);
        }
    }

    /** 表の品目コード列。左寄り中央 */
    private PIX clipCodeColumn(PIX pix) {
        int width = pixGetWidth(pix);
        int height = pixGetHeight(pix);
        if (width < 40 || height < 40) {
            return null;
        }
        int x = width * 22 / 100;
        // 列の上端が先頭行を切っていた
        int y = height * 28 / 100;
        int columnWidth = width * 24 / 100;
        int columnHeight = height * 38 / 100;
        BOX box = boxCreate(x, y, columnWidth, columnHeight);
        try {
            return pixClipRectangle(pix, box, (BOX) null);
        } finally {
            boxDestroy(box);
        }
    }

    /** 1枚の画像を読む。全体のときは品番、部分のときはその1行 */
    private String readDeliveryNotePix(TessBaseAPI reader, PIX pix, boolean multiRow) {
        return readDeliveryNotePix(reader, pix, multiRow, false);
    }

    private String readDeliveryNotePix(TessBaseAPI reader, PIX pix, boolean multiRow, boolean compactSpaces) {
        reader.SetImage(pix);
        BytePointer text = reader.GetUTF8Text();
        try {
            String raw = text == null || text.isNull() ? "" : text.getString();
            if (multiRow) {
                return extractProductCodes(raw, compactSpaces);
            }
            // 1行の枠でも品目コードがあればそれだけ返す。品名が混ざると検索できない
            String codes = extractProductCodes(raw, false);
            if (!codes.isEmpty()) {
                return codes.split("\\R", 2)[0];
            }
            return joinDeliveryNoteRow(raw);
        } finally {
            if (text != null && !text.isNull()) {
                text.deallocate();
            }
            reader.Clear();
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
     * 表の各行から品番だけを、上から順に返す。
     * 空行や手書きは品番の形でなければ捨てる。同じ品番が複数行にあれば残す。
     */
    private String extractProductCodes(String text) {
        return extractProductCodes(text, false);
    }

    private String extractProductCodes(String text, boolean compactSpaces) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        // 品番の横線が「ー」「—」でも、英数字のハイフンとして扱う
        text = text.replace('—', '-').replace('–', '-').replace('－', '-').replace('ー', '-').replace('−', '-')
                .replaceAll("(?<=[A-Za-z0-9])一(?=[A-Za-z0-9])", "-")
                .replaceAll("(?<=[0-9])\\s*/\\s*(?=[0-9])", "-");
        if (compactSpaces) {
            text = text.replaceAll("[\\s　]", "");
        }
        List<String> codes = new ArrayList<>();
        Matcher wrapped = PRODUCT_CODE_IN_PARENS.matcher(text);
        while (wrapped.find()) {
            String code = normalizeProductCode(wrapped.group(1));
            if (isProductCode(code)) {
                codes.add(code);
            }
        }
        if (codes.isEmpty()) {
            Matcher plain = PRODUCT_CODE_PLAIN.matcher(text);
            while (plain.find()) {
                String code = normalizeProductCode(plain.group());
                if (isProductCode(code)) {
                    codes.add(code);
                }
            }
        }
        return String.join("\n", codes);
    }

    private String normalizeProductCode(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.replaceAll("[\\s　]", "").toUpperCase();
    }

    /** MB3002P-706-00 や EX03F-7 のような品番か。横倒しの誤読はここで落とす */
    private boolean isProductCode(String code) {
        return code != null && code.matches("[A-Z]{1,6}(?:[0-9]{2,6}[A-Z]{0,6}|[0-9][A-Z]{1,6})(-[A-Z]{1,2})?(-[0-9]{1,4})+");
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
