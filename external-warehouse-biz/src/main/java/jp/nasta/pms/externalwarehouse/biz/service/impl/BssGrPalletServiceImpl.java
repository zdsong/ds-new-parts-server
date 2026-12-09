package jp.nasta.pms.externalwarehouse.biz.service.impl;

import jp.nasta.pms.common.biz.domain.bo.OptionsParamBo;
import jp.nasta.pms.common.biz.domain.entity.BssGrPalletDetailEntity;
import jp.nasta.pms.common.biz.domain.entity.BssGrPalletEntity;
import jp.nasta.pms.common.biz.domain.entity.MastLocationEntity;
import jp.nasta.pms.common.biz.enums.BssPrintedFlgEnum;
import jp.nasta.pms.common.biz.enums.ExternalWarehousePgIdEnum;
import jp.nasta.pms.common.biz.service.IExternalWarehouseCommonService;
import jp.nasta.pms.common.exception.ServiceException;
import jp.nasta.pms.common.utils.DateUtils;
import jp.nasta.pms.common.utils.MessageUtils;
import jp.nasta.pms.common.utils.SecurityUtils;
import jp.nasta.pms.common.utils.StringUtils;
import jp.nasta.pms.common.utils.uuid.IdUtils;
import jp.nasta.pms.common.biz.domain.vo.OptionsKeyValueVo;
import jp.nasta.pms.externalwarehouse.biz.domain.bo.BssGrPalletBo;
import jp.nasta.pms.externalwarehouse.biz.domain.bo.BssGrPalletSearchBo;
import jp.nasta.pms.externalwarehouse.biz.domain.vo.BssGrPalletVo;
import jp.nasta.pms.externalwarehouse.biz.mapper.BssGrPalletMapper;
import jp.nasta.pms.externalwarehouse.biz.service.IBssGrPalletService;
import jp.nasta.pms.externalwarehouse.biz.service.IBssInventoryService;
import jp.nasta.pms.externalwarehouse.biz.service.IMastLocationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * パレット Service業務処理 (bss_gr_pallet / bss_gr_pallet_detail)
 *
 * @author nextosd
 */
@Service
public class BssGrPalletServiceImpl implements IBssGrPalletService {

    /**
     * 登録プログラムＩＤ：パレット番号発番
     */
    private static final String PG_ID_CREATE = ExternalWarehousePgIdEnum.SP301.getCode();

    /**
     * 更新プログラムＩＤ：パレット情報詳細
     */
    private static final String PG_ID_UPDATE = ExternalWarehousePgIdEnum.SP305.getCode();

    /**
     * 使用可否：使用可
     */
    private static final String USABLE_FLAG_USABLE = "0";

    /**
     * 初物フラグ：通常
     */
    private static final String FIRST_OF_SEASON_OFF = "0";

    /**
     * パレット状態：作成
     */
    private static final String PALLET_STATUS_CREATE = "create";

    /**
     * パレット状態：入庫
     */
    private static final String PALLET_STATUS_PA = "pa";

    /**
     * 登録プログラムＩＤ：ロケ入庫登録
     */
    private static final String PG_ID_INBOUND = ExternalWarehousePgIdEnum.SP401.getCode();

    /**
     * 担当者の最大桁数
     */
    private static final int ASSIGNEE_MAX = 20;

    @Autowired
    private BssGrPalletMapper bssGrPalletMapper;

    @Autowired
    private IExternalWarehouseCommonService commonService;

    @Autowired
    private IBssInventoryService bssInventoryService;

    @Autowired
    private IMastLocationService mastLocationService;

    /**
     * パレットを検索リスト
     *
     * @param searchBo 検索パラメータ
     * @return パレットリスト（積載明細を含む）
     */
    @Override
    public List<BssGrPalletVo> selectList(BssGrPalletSearchBo searchBo) {
        if (searchBo == null) {
            searchBo = new BssGrPalletSearchBo();
        }
        // 状態はカンマ区切りで複数指定できる。未指定のときは絞り込まない
        if (CollectionUtils.isEmpty(searchBo.getPalletStatuses())) {
            searchBo.setPalletStatuses(splitCodes(searchBo.getPalletStatus()));
        }
        List<BssGrPalletVo> palletList = bssGrPalletMapper.selectList(searchBo);
        if (CollectionUtils.isEmpty(palletList)) {
            return palletList;
        }

        // 一覧に表示するパレットの積載明細をまとめて取得する（1 パレットずつ取得しない）
        List<String> palletNos = palletList.stream()
                .map(BssGrPalletVo::getPalletNo)
                .collect(Collectors.toList());
        Map<String, List<BssGrPalletDetailEntity>> detailMap = bssGrPalletMapper
                .selectDetailsByPalletNos(palletNos)
                .stream()
                .collect(Collectors.groupingBy(BssGrPalletDetailEntity::getPalletNo));

        palletList.forEach(pallet -> pallet.setDetails(
                detailMap.getOrDefault(pallet.getPalletNo(), new ArrayList<>())));
        return palletList;
    }

    /**
     * パレット番号を検索
     *
     * @param palletNo パレット番号
     * @return パレット情報（積載明細を含む）
     */
    @Override
    public BssGrPalletVo selectByPalletNo(String palletNo) {
        if (StringUtils.isEmpty(palletNo)) {
            return null;
        }
        String key = palletNo.trim();
        BssGrPalletVo pallet = bssGrPalletMapper.selectByPalletNo(key);
        String matchedBarcode = null;
        String matchedSubNo = null;
        // 番号表のバーコードは明細の13桁。パレット番号で見つからなければバーコードで引く
        if (pallet == null) {
            String resolved = bssGrPalletMapper.selectPalletNoByBarcode(key);
            if (StringUtils.isNotEmpty(resolved)) {
                pallet = bssGrPalletMapper.selectByPalletNo(resolved);
                matchedBarcode = key;
            }
        }
        // 印刷の全番号（パレット番号-支番）でも、その支番を先頭にする
        if (pallet == null && key.matches(".*-\\d{2}$")) {
            String header = key.replaceFirst("-\\d{2}$", "");
            pallet = bssGrPalletMapper.selectByPalletNo(header);
            matchedSubNo = key.substring(key.lastIndexOf('-') + 1);
        }
        if (pallet == null) {
            return null;
        }
        List<String> palletNos = new ArrayList<>();
        palletNos.add(pallet.getPalletNo());
        List<BssGrPalletDetailEntity> details = bssGrPalletMapper.selectDetailsByPalletNos(palletNos);
        if (StringUtils.isNotEmpty(matchedSubNo)) {
            BssGrPalletDetailEntity matched = findBySubNo(details, matchedSubNo);
            moveDetailFirst(details, matched);
        } else {
            moveMatchedBarcodeFirst(details, matchedBarcode);
        }
        pallet.setDetails(details);
        return pallet;
    }

    /**
     * パレット番号が重複していないか確認する
     *
     * @param palletNo パレット番号
     * @return true:重複なし / false:重複あり
     */
    @Override
    public boolean checkPalletNoUnique(String palletNo) {
        return bssGrPalletMapper.countByPalletNo(palletNo) == 0;
    }

    /**
     * パレット番号を発番し、パレット情報を登録する
     *
     * @param bo パレット（積載明細を含む）
     * @return 登録件数（ヘッダ）
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public int insertPallet(BssGrPalletBo bo) {
        // パレット番号が未指定の場合は採番する（採番結果は呼び出し元へ返す）
        if (StringUtils.isEmpty(bo.getPalletNo())) {
            bo.setPalletNo(commonService.generatePalletNo(bo.getClassification()));
        }

        Date now = new Date();
        String username = SecurityUtils.getLoginUser().getUsername();

        bo.setId(IdUtils.nextIdStr());
        // 担当者が未指定のときはログインユーザーを入れる
        if (StringUtils.isEmpty(bo.getAssigneeBy())) {
            bo.setAssigneeBy(username);
        }
        bo.setVersion(1);
        bo.setCreateTime(now);
        bo.setCreateBy(username);
        bo.setCreatePgId(PG_ID_CREATE);
        bo.setUpdateTime(now);
        bo.setUpdateBy(username);
        bo.setUpdatePgId(PG_ID_CREATE);
        normalizeHeader(bo);

        int rows = bssGrPalletMapper.insert(bo);
        insertDetails(bo.getPalletNo(), bo.getDetails(), now, username, PG_ID_CREATE);
        return rows;
    }

    /**
     * パレット情報を更新する（積載明細は入れ替える）
     *
     * @param bo パレット（積載明細を含む）
     * @return 更新件数（ヘッダ）。0 の場合は排他エラー
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public int updatePallet(BssGrPalletBo bo) {
        // 印刷済みかどうかは明細の支番で判断する。ヘッダの印刷フラグでは止めない
        BssGrPalletVo current = selectByPalletNo(bo.getPalletNo());
        if (current == null) {
            // パレット番号は存在しません。
            throw new ServiceException(MessageUtils.message("E0016", MessageUtils.message("label.palletNo")));
        }
        List<BssGrPalletDetailEntity> existing = current.getDetails() == null
                ? List.of() : current.getDetails();
        // 印刷済みの支番があるとき、区分と移動先倉庫は変えない
        if (anyPrinted(existing) && headerPrintedContentChanged(current, bo)) {
            throw new ServiceException(MessageUtils.message("E0068"));
        }
        assertPrintedDetailsKept(existing, bo.getDetails());

        Date now = new Date();
        String username = SecurityUtils.getLoginUser().getUsername();

        if (StringUtils.isEmpty(bo.getAssigneeBy())) {
            bo.setAssigneeBy(current.getAssigneeBy());
        }
        bo.setUpdateTime(now);
        bo.setUpdateBy(username);
        bo.setUpdatePgId(PG_ID_UPDATE);
        normalizeHeader(bo);

        int rows = bssGrPalletMapper.update(bo);
        if (rows == 0) {
            // バージョン不一致（他のユーザーが先に更新した）ため、明細は更新しない
            return 0;
        }

        // 印刷済みの支番は残し、未印刷の支番だけ入れ替える
        bssGrPalletMapper.deleteUnprintedDetails(bo.getPalletNo());
        insertUnprintedDetails(bo.getPalletNo(), bo.getDetails(), existing, now, username, PG_ID_UPDATE);
        return rows;
    }

    /**
     * パレット情報を物理削除する（積載明細も削除する）
     *
     * @param entity パレット
     * @return 削除件数（ヘッダ）
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public int deletePallet(BssGrPalletEntity entity) {
        BssGrPalletVo current = selectByPalletNo(entity.getPalletNo());
        if (current != null && anyPrinted(current.getDetails())) {
            // 印刷済みの支番があるパレットは削除しない
            throw new ServiceException(MessageUtils.message("E0068"));
        }
        // 明細を先に消してからヘッダを消す
        bssGrPalletMapper.deleteDetailsByPalletNo(entity.getPalletNo());
        return bssGrPalletMapper.deletePhysically(entity.getPalletNo());
    }

    /**
     * 同じパレットへ次の支番を追加する。パレット番号は新しく採らない
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public String appendDetail(String palletNo, BssGrPalletBo bo) {
        if (StringUtils.isEmpty(palletNo)) {
            throw new ServiceException(MessageUtils.message("E0003",
                    MessageUtils.message("label.palletNo")));
        }
        BssGrPalletDetailEntity detail = bo == null || CollectionUtils.isEmpty(bo.getDetails())
                ? null : bo.getDetails().get(0);
        if (detail == null || StringUtils.isEmpty(detail.getItemCode())) {
            throw new ServiceException(MessageUtils.message("E0003",
                    MessageUtils.message("label.partItemCode")));
        }
        if (detail.getStorageQty() == null || detail.getStorageQty().compareTo(BigDecimal.ZERO) <= 0) {
            throw new ServiceException(MessageUtils.message("E0069",
                    MessageUtils.message("label.storageQty")));
        }
        BssGrPalletVo pallet = selectByPalletNo(palletNo.trim());
        if (pallet == null) {
            throw new ServiceException(MessageUtils.message("E0016",
                    MessageUtils.message("label.palletNo")));
        }

        Date now = new Date();
        String username = SecurityUtils.getLoginUser().getUsername();
        // 既存の支番の次を振る。印刷済みの支番は飛ばさない
        String subNo = nextSubNo(pallet.getDetails());
        detail.setId(IdUtils.nextIdStr());
        detail.setPalletNo(pallet.getPalletNo());
        detail.setPalletSubNo(subNo);
        detail.setPrintedFlg(BssPrintedFlgEnum.UNPRINTED.getCode());
        detail.setVersion(1);
        detail.setCreateTime(now);
        detail.setCreateBy(username);
        detail.setCreatePgId(PG_ID_CREATE);
        detail.setUpdateTime(now);
        detail.setUpdateBy(username);
        detail.setUpdatePgId(PG_ID_CREATE);
        if (StringUtils.isEmpty(detail.getUsableFlag())) {
            detail.setUsableFlag(USABLE_FLAG_USABLE);
        }
        if (StringUtils.isEmpty(detail.getPalletStatus())) {
            detail.setPalletStatus(PALLET_STATUS_CREATE);
        }
        // 初物フラグ・備考・バーコードは、この支番の明細にだけ書く
        fillDetailIssue(detail);
        bssGrPalletMapper.insertDetail(detail);
        return subNo;
    }

    /**
     * 指定した支番だけを印刷済みにする。他の支番とヘッダは印刷済みにしない
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public int updatePrintedFlg(String palletNo, String palletSubNo) {
        if (StringUtils.isEmpty(palletNo) || StringUtils.isEmpty(palletSubNo)) {
            return 0;
        }
        BssGrPalletVo current = selectByPalletNo(palletNo.trim());
        if (current == null || CollectionUtils.isEmpty(current.getDetails())) {
            return 0;
        }
        BssGrPalletDetailEntity target = findBySubNo(current.getDetails(), palletSubNo);
        if (target == null) {
            return 0;
        }
        // すでに印刷済みの支番は、そのまま印刷できる
        if (isPrinted(target)) {
            return 1;
        }
        return bssGrPalletMapper.updateDetailPrintedFlg(
                current.getPalletNo(),
                target.getPalletSubNo(),
                BssPrintedFlgEnum.PRINTED.getCode(),
                new Date(),
                SecurityUtils.getLoginUser().getUsername(),
                PG_ID_UPDATE);
    }

    /**
     * 読み取ったロケ番が、予定倉庫（パレットの保管場所）のロケか確認する
     *
     * @param whCd  予定倉庫コード
     * @param locCd 読み取ったロケ番
     * @return ロケーション
     */
    @Override
    public MastLocationEntity findInboundLocation(String whCd, String locCd) {
        if (StringUtils.isEmpty(whCd)) {
            throw new ServiceException(MessageUtils.message("E0023", MessageUtils.message("label.warehouse")));
        }
        // 先にロケーションマスタへ存在するか確認する
        List<MastLocationEntity> locations = mastLocationService.selectExistingLocations(locCd);
        for (MastLocationEntity location : locations) {
            if (whCd.trim().equals(location.getWhCd())) {
                return location;
            }
        }
        // 読み取ったロケ番は移動先倉庫のロケではありません。
        throw new ServiceException(MessageUtils.message("E0075"));
    }

    /**
     * ロケ入庫を確定する。パレット状態を入庫にし、在庫情報詳細と在庫履歴を登録する
     *
     * @param palletNo    パレット番号
     * @param locCd       入庫ロケ
     * @param palletSubNo 入庫する支番
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void receiveInbound(String palletNo, String locCd, String palletSubNo) {
        if (StringUtils.isEmpty(palletNo)) {
            throw new ServiceException(MessageUtils.message("E0003", MessageUtils.message("label.palletNo")));
        }
        if (StringUtils.isEmpty(palletSubNo)) {
            throw new ServiceException(MessageUtils.message("E0003", MessageUtils.message("label.palletSubNo")));
        }
        BssGrPalletVo pallet = selectByPalletNo(palletNo.trim());
        if (pallet == null) {
            throw new ServiceException(MessageUtils.message("E0016", MessageUtils.message("label.palletNo")));
        }
        // 画面に出ている支番だけ入庫する。同じパレットの他の支番は変えない
        BssGrPalletDetailEntity target = findBySubNo(pallet.getDetails(), palletSubNo);
        if (target == null) {
            throw new ServiceException(MessageUtils.message("E0016", MessageUtils.message("label.palletSubNo")));
        }
        if (!PALLET_STATUS_CREATE.equals(target.getPalletStatus())) {
            throw new ServiceException(MessageUtils.message("E0074", palletStatusLabel(List.of(target))));
        }

        MastLocationEntity location = findInboundLocation(pallet.getWhCd(), locCd);
        Date now = new Date();
        String username = SecurityUtils.getLoginUser().getUsername();
        String inboundDate = DateUtils.parseDateToStr(DateUtils.YYYY_MM_DD_HH_MM_SS, now);
        int rows = bssGrPalletMapper.updateDetailStatus(
                pallet.getPalletNo(), target.getPalletSubNo(), PALLET_STATUS_PA, PALLET_STATUS_CREATE, inboundDate,
                now, username, PG_ID_INBOUND);
        if (rows == 0) {
            throw new ServiceException(MessageUtils.message("E0074", palletStatusLabel(List.of(target))));
        }

        // 入庫したロケはパレットへ、入庫日はこの支番の明細へ残す
        String zoneCd = location.getZoneCd() == null ? StringUtils.EMPTY : location.getZoneCd();
        BssGrPalletEntity header = new BssGrPalletEntity();
        header.setPalletNo(pallet.getPalletNo());
        header.setLocCd(location.getLocCd());
        header.setZoneCd(zoneCd);
        header.setUpdateTime(now);
        header.setUpdateBy(username);
        header.setUpdatePgId(PG_ID_INBOUND);
        bssGrPalletMapper.updateInboundPlace(header);

        target.setPalletStatus(PALLET_STATUS_PA);
        target.setInboundDate(inboundDate);
        pallet.setLocCd(location.getLocCd());
        pallet.setZoneCd(zoneCd);
        pallet.setDetails(List.of(target));
        bssInventoryService.registerInboundFromPallet(pallet, PG_ID_INBOUND);
    }

    /**
     * 入庫できない明細のパレット状態名を、辞書の表示名で返す
     */
    private String palletStatusLabel(List<BssGrPalletDetailEntity> details) {
        String status = StringUtils.EMPTY;
        if (!CollectionUtils.isEmpty(details)) {
            for (BssGrPalletDetailEntity detail : details) {
                if (!PALLET_STATUS_CREATE.equals(detail.getPalletStatus())) {
                    status = StringUtils.trimToEmpty(detail.getPalletStatus());
                    break;
                }
            }
        }
        if (StringUtils.isEmpty(status)) {
            return status;
        }
        OptionsParamBo param = new OptionsParamBo();
        param.setCmdOptionName("bss_pallet_status");
        List<OptionsKeyValueVo> options = commonService.getCommonOptions(param);
        if (!CollectionUtils.isEmpty(options)) {
            for (OptionsKeyValueVo option : options) {
                if (status.equals(option.getKey()) && StringUtils.isNotEmpty(option.getValue())) {
                    return option.getValue();
                }
            }
        }
        return status;
    }

    /**
     * 積載明細を登録する。支番は並び順で 01 から振る。
     *
     * @param palletNo パレット番号
     * @param details  積載明細
     * @param now      登録日時
     * @param username 登録者
     * @param pgId     プログラムＩＤ
     */
    private void insertDetails(String palletNo, List<BssGrPalletDetailEntity> details,
                               Date now, String username, String pgId) {
        if (CollectionUtils.isEmpty(details)) {
            return;
        }
        int seq = 1;
        for (BssGrPalletDetailEntity detail : details) {
            detail.setId(IdUtils.nextIdStr());
            detail.setPalletNo(palletNo);
            // 支番は 2 桁（01〜）。印刷する番号はパレット番号の後ろに付ける
            detail.setPalletSubNo(String.format("%02d", seq));
            seq++;
            detail.setPrintedFlg(BssPrintedFlgEnum.UNPRINTED.getCode());
            detail.setVersion(1);
            detail.setCreateTime(now);
            detail.setCreateBy(username);
            detail.setCreatePgId(pgId);
            detail.setUpdateTime(now);
            detail.setUpdateBy(username);
            detail.setUpdatePgId(pgId);
            if (StringUtils.isEmpty(detail.getUsableFlag())) {
                detail.setUsableFlag(USABLE_FLAG_USABLE);
            }
            if (StringUtils.isEmpty(detail.getPalletStatus())) {
                detail.setPalletStatus(PALLET_STATUS_CREATE);
            }
            fillDetailIssue(detail);
            bssGrPalletMapper.insertDetail(detail);
        }
    }

    /**
     * 必須項目（NOT NULL）とフラグの未設定値を揃える
     *
     * @param entity パレット
     */
    private void normalizeHeader(BssGrPalletEntity entity) {
        if (entity.getLocCd() == null) {
            entity.setLocCd(StringUtils.EMPTY);
        }
        if (entity.getAssigneeBy() != null) {
            entity.setAssigneeBy(StringUtils.substring(entity.getAssigneeBy().trim(), 0, ASSIGNEE_MAX));
        }
    }

    /**
     * カンマ区切りのコードを検索用のリストにする
     */
    private List<String> splitCodes(String codes) {
        if (StringUtils.isEmpty(codes)) {
            return List.of();
        }
        return Arrays.stream(codes.split(","))
                .map(String::trim)
                .filter(StringUtils::isNotEmpty)
                .collect(Collectors.toList());
    }

    /**
     * 未印刷の明細だけ登録し直す。印刷済みの支番は呼び出し側で残してある
     */
    private void insertUnprintedDetails(String palletNo, List<BssGrPalletDetailEntity> incoming,
                                        List<BssGrPalletDetailEntity> existing,
                                        Date now, String username, String pgId) {
        if (CollectionUtils.isEmpty(incoming)) {
            return;
        }
        int next = maxSubNo(existing) + 1;
        for (BssGrPalletDetailEntity detail : incoming) {
            BssGrPalletDetailEntity previous = findBySubNo(existing, detail.getPalletSubNo());
            // 印刷済みの支番は残しているので、ここでは登録しない
            if (previous != null && isPrinted(previous)) {
                continue;
            }
            if (previous != null) {
                detail.setPalletSubNo(previous.getPalletSubNo());
                // 採番済みのバーコードと入庫日は、未印刷の支番を入れ直しても変えない
                if (StringUtils.isNotEmpty(previous.getBarcode())) {
                    detail.setBarcode(previous.getBarcode());
                }
                if (StringUtils.isEmpty(detail.getInboundDate())) {
                    detail.setInboundDate(previous.getInboundDate());
                }
            } else {
                detail.setPalletSubNo(String.format("%02d", next));
                next++;
            }
            detail.setId(IdUtils.nextIdStr());
            detail.setPalletNo(palletNo);
            detail.setPrintedFlg(BssPrintedFlgEnum.UNPRINTED.getCode());
            detail.setVersion(1);
            detail.setCreateTime(now);
            detail.setCreateBy(username);
            detail.setCreatePgId(pgId);
            detail.setUpdateTime(now);
            detail.setUpdateBy(username);
            detail.setUpdatePgId(pgId);
            if (StringUtils.isEmpty(detail.getUsableFlag())) {
                detail.setUsableFlag(USABLE_FLAG_USABLE);
            }
            if (StringUtils.isEmpty(detail.getPalletStatus())) {
                detail.setPalletStatus(PALLET_STATUS_CREATE);
            }
            fillDetailIssue(detail);
            bssGrPalletMapper.insertDetail(detail);
        }
    }

    /**
     * 印刷済みの支番がリクエストから消えていないか、内容が変わっていないかを確認する
     */
    private void assertPrintedDetailsKept(List<BssGrPalletDetailEntity> existing,
                                          List<BssGrPalletDetailEntity> incoming) {
        if (CollectionUtils.isEmpty(existing)) {
            return;
        }
        for (BssGrPalletDetailEntity printed : existing) {
            if (!isPrinted(printed)) {
                continue;
            }
            BssGrPalletDetailEntity sent = findBySubNo(incoming, printed.getPalletSubNo());
            if (sent == null
                    || !StringUtils.trimToEmpty(printed.getItemCode()).equals(StringUtils.trimToEmpty(sent.getItemCode()))
                    || compareQty(printed.getStorageQty(), sent.getStorageQty()) != 0
                    || !StringUtils.trimToEmpty(printed.getFirstOfSeasonFlg()).equals(StringUtils.trimToEmpty(sent.getFirstOfSeasonFlg()))
                    || !StringUtils.trimToEmpty(printed.getSysMemo()).equals(StringUtils.trimToEmpty(sent.getSysMemo()))
                    || !StringUtils.trimToEmpty(printed.getMemo1()).equals(StringUtils.trimToEmpty(sent.getMemo1()))
                    || !StringUtils.trimToEmpty(printed.getMemo2()).equals(StringUtils.trimToEmpty(sent.getMemo2()))
                    || !StringUtils.trimToEmpty(printed.getBarcode()).equals(StringUtils.trimToEmpty(sent.getBarcode()))) {
                throw new ServiceException(MessageUtils.message("E0068"));
            }
        }
    }

    /**
     * 印刷済み支番があるとき、パレット全体で共通の区分と倉庫が変わったか
     */
    private boolean headerPrintedContentChanged(BssGrPalletVo current, BssGrPalletBo bo) {
        return !StringUtils.trimToEmpty(current.getClassification()).equals(StringUtils.trimToEmpty(bo.getClassification()))
                || !StringUtils.trimToEmpty(current.getWhCd()).equals(StringUtils.trimToEmpty(bo.getWhCd()));
    }

    /**
     * 支番の初物フラグ・備考・13桁バーコードを明細へ揃える
     */
    private void fillDetailIssue(BssGrPalletDetailEntity detail) {
        if (StringUtils.isEmpty(detail.getFirstOfSeasonFlg())) {
            detail.setFirstOfSeasonFlg(FIRST_OF_SEASON_OFF);
        }
        if (StringUtils.isEmpty(detail.getBarcode())) {
            detail.setBarcode(newBarcode());
        }
    }

    /**
     * 明細バーコードを採番する。既に使われている値は採り直す
     */
    private String newBarcode() {
        for (int i = 0; i < 5; i++) {
            String barcode = IdUtils.nextBarcode13();
            if (bssGrPalletMapper.countByDetailBarcode(barcode) == 0) {
                return barcode;
            }
        }
        throw new ServiceException(MessageUtils.message("E0016", MessageUtils.message("label.palletNo")));
    }

    /**
     * 読み取ったバーコードの支番を先頭にする
     */
    /**
     * 読み取った支番を明細の先頭に置く
     */
    private void moveDetailFirst(List<BssGrPalletDetailEntity> details, BssGrPalletDetailEntity target) {
        if (CollectionUtils.isEmpty(details) || target == null) {
            return;
        }
        int index = details.indexOf(target);
        if (index > 0) {
            details.add(0, details.remove(index));
        }
    }

    private void moveMatchedBarcodeFirst(List<BssGrPalletDetailEntity> details, String barcode) {
        if (CollectionUtils.isEmpty(details) || StringUtils.isEmpty(barcode)) {
            return;
        }
        for (int i = 0; i < details.size(); i++) {
            if (barcode.equals(StringUtils.trimToEmpty(details.get(i).getBarcode()))) {
                if (i > 0) {
                    details.add(0, details.remove(i));
                }
                return;
            }
        }
    }

    private boolean anyPrinted(List<BssGrPalletDetailEntity> details) {
        if (CollectionUtils.isEmpty(details)) {
            return false;
        }
        for (BssGrPalletDetailEntity detail : details) {
            if (isPrinted(detail)) {
                return true;
            }
        }
        return false;
    }

    private boolean isPrinted(BssGrPalletDetailEntity detail) {
        return detail != null && BssPrintedFlgEnum.PRINTED.getCode().equals(detail.getPrintedFlg());
    }

    private BssGrPalletDetailEntity findBySubNo(List<BssGrPalletDetailEntity> details, String subNo) {
        if (CollectionUtils.isEmpty(details) || StringUtils.isEmpty(subNo)) {
            return null;
        }
        int target = parseSubNo(subNo);
        for (BssGrPalletDetailEntity detail : details) {
            if (parseSubNo(detail.getPalletSubNo()) == target) {
                return detail;
            }
        }
        return null;
    }

    private int maxSubNo(List<BssGrPalletDetailEntity> details) {
        int max = 0;
        if (CollectionUtils.isEmpty(details)) {
            return max;
        }
        for (BssGrPalletDetailEntity detail : details) {
            max = Math.max(max, parseSubNo(detail.getPalletSubNo()));
        }
        return max;
    }

    /**
     * 次の支番。既存が無ければ 01
     */
    private String nextSubNo(List<BssGrPalletDetailEntity> details) {
        return String.format("%02d", maxSubNo(details) + 1);
    }

    private int parseSubNo(String subNo) {
        if (StringUtils.isEmpty(subNo)) {
            return 0;
        }
        try {
            return Integer.parseInt(subNo.trim());
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    private int compareQty(BigDecimal left, BigDecimal right) {
        BigDecimal a = left == null ? BigDecimal.ZERO : left;
        BigDecimal b = right == null ? BigDecimal.ZERO : right;
        return a.compareTo(b);
    }
}
