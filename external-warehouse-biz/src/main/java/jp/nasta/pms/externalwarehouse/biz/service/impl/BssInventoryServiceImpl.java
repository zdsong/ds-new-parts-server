package jp.nasta.pms.externalwarehouse.biz.service.impl;

import jp.nasta.pms.common.biz.domain.entity.BssGrPalletDetailEntity;
import jp.nasta.pms.common.biz.domain.entity.BssGrPalletEntity;
import jp.nasta.pms.common.biz.domain.entity.BssInventoryDetailEntity;
import jp.nasta.pms.common.biz.domain.entity.BssInventoryHistoryEntity;
import jp.nasta.pms.common.biz.domain.entity.MastItemEntity;
import jp.nasta.pms.common.biz.domain.entity.MastLocationEntity;
import jp.nasta.pms.common.biz.enums.BssInvOrderTypeEnum;
import jp.nasta.pms.common.biz.enums.BssInventoryHistStatusEnum;
import jp.nasta.pms.common.biz.enums.BssInventoryLastStatusEnum;
import jp.nasta.pms.common.biz.enums.BssInventoryStatusEnum;
import jp.nasta.pms.common.biz.enums.ExternalWarehousePgIdEnum;
import jp.nasta.pms.common.biz.service.IExternalWarehouseCommonService;
import jp.nasta.pms.common.biz.utils.EntityAuditHelper;
import jp.nasta.pms.common.exception.ServiceException;
import jp.nasta.pms.common.utils.DateUtils;
import jp.nasta.pms.common.utils.MessageUtils;
import jp.nasta.pms.common.utils.SecurityUtils;
import jp.nasta.pms.common.utils.StringUtils;
import jp.nasta.pms.common.utils.uuid.IdUtils;
import jp.nasta.pms.externalwarehouse.biz.domain.bo.BssInventoryInboundLineBo;
import jp.nasta.pms.externalwarehouse.biz.domain.bo.BssInventorySearchBo;
import jp.nasta.pms.externalwarehouse.biz.domain.vo.*;
import jp.nasta.pms.externalwarehouse.biz.mapper.BssGrPalletMapper;
import jp.nasta.pms.externalwarehouse.biz.mapper.BssInventoryMapper;
import jp.nasta.pms.externalwarehouse.biz.service.IBssInventoryService;
import jp.nasta.pms.externalwarehouse.biz.service.IMastLocationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 在庫情報 Service業務処理
 *
 * @author nextosd
 */
@Service
public class BssInventoryServiceImpl implements IBssInventoryService {

    /**
     * 登録プログラムＩＤ：パレット情報詳細
     */
    private static final String PG_ID = ExternalWarehousePgIdEnum.SP305.getCode();

    /**
     * 登録プログラムＩＤ：倉庫内移動
     */
    private static final String PG_ID_INTERNAL_MOVE = ExternalWarehousePgIdEnum.SP701.getCode();

    /**
     * 初期バージョン
     */
    private static final int INITIAL_VERSION = 1;

    /**
     * 登録者の最大桁数
     */
    private static final int OPERATOR_MAX = 20;

    /**
     * 入出庫担当者の最大桁数
     */
    private static final int IO_OPERATOR_MAX = 50;

    /**
     * 品目名の最大桁数
     */
    private static final int ITEM_NAME_MAX = 52;

    /**
     * 単位の最大桁数
     */
    private static final int UOM_MAX = 10;

    /**
     * バーコードの最大桁数
     */
    private static final int BARCODE_MAX = 20;

    /**
     * 入出庫日時の最大桁数
     */
    private static final int IO_DATETIME_MAX = 20;

    /**
     * 備考の最大桁数
     */
    private static final int REMARKS_MAX = 500;

    /**
     * 保管期間の最大桁数
     */
    private static final int STORAGE_PERIOD_MAX = 10;

    @Autowired
    private BssInventoryMapper bssInventoryMapper;

    @Autowired
    private BssGrPalletMapper bssGrPalletMapper;

    @Autowired
    private IMastLocationService mastLocationService;

    @Autowired
    private IExternalWarehouseCommonService externalWarehouseCommonService;

    /**
     * パレット番号表の初回印刷に合わせて、在庫情報詳細と在庫履歴を登録する
     *
     * @param pallet パレット情報（積載明細を含む）
     */
    @Override
    public void registerInboundFromPallet(BssGrPalletVo pallet) {
        registerInboundFromPallet(pallet, PG_ID);
    }

    /**
     * パレットの入庫に合わせて、在庫情報詳細と在庫履歴を登録する
     *
     * @param pallet パレット情報（積載明細と入庫ロケを含む）
     * @param pgId   登録プログラムＩＤ
     */
    @Override
    public void registerInboundFromPallet(BssGrPalletVo pallet, String pgId) {
        if (pallet == null || CollectionUtils.isEmpty(pallet.getDetails())) {
            throw new ServiceException(MessageUtils.message("E0003", MessageUtils.message("label.loadedItem")));
        }
        String programId = StringUtils.isEmpty(pgId) ? PG_ID : pgId;

        Date now = new Date();
        String username = SecurityUtils.getLoginUser().getUsername();
        String operator = StringUtils.substring(username, 0, OPERATOR_MAX);
        String ioOperator = StringUtils.substring(username, 0, IO_OPERATOR_MAX);
        // パレット表に保管期間は無いため、在庫履歴の保管期間は空にする
        String storagePeriod = null;
        Map<String, MastItemEntity> itemMap = loadItems(pallet.getDetails());

        for (BssGrPalletDetailEntity line : pallet.getDetails()) {
            BssInventoryInboundLineBo inboundLine = toInboundLine(pallet, line, itemMap);
            String ioDatetime = resolveIoDatetime(line.getInboundDate(), now);
            insertDetail(pallet, inboundLine, now, operator, programId);
            insertHistory(pallet, inboundLine, inboundLine.getZoneCd(), ioDatetime, ioOperator, storagePeriod, now, operator, programId);
        }
    }

    /**
     * 画面の積載明細を、在庫登録で共通に使う内容へ揃える
     *
     * @param pallet  パレット情報
     * @param line    積載明細
     * @param itemMap 品目マスタ
     * @return 在庫登録行
     */
    private BssInventoryInboundLineBo toInboundLine(BssGrPalletVo pallet, BssGrPalletDetailEntity line,
                                      Map<String, MastItemEntity> itemMap) {
        if (StringUtils.isEmpty(line.getItemCode())) {
            throw new ServiceException(MessageUtils.message("E0003", MessageUtils.message("label.partItemCode")));
        }
        if (line.getStorageQty() == null) {
            throw new ServiceException(MessageUtils.message("E0003", MessageUtils.message("label.storageQty")));
        }
        if (line.getStorageQty().compareTo(BigDecimal.ZERO) <= 0) {
            throw new ServiceException(MessageUtils.message("E0069", MessageUtils.message("label.storageQty")));
        }

        MastItemEntity item = itemMap.get(line.getItemCode());
        String masterName = item == null ? null : item.getItemName();
        String masterUom = item == null ? null : item.getPrztic();
        String itemName = firstNonBlank(line.getItemName(), masterName, line.getItemCode());

        BssInventoryInboundLineBo inboundLine = new BssInventoryInboundLineBo();
        inboundLine.setItemCode(line.getItemCode().trim());
        inboundLine.setItemName(StringUtils.substring(itemName, 0, ITEM_NAME_MAX));
        inboundLine.setUom(StringUtils.substring(StringUtils.trimToNull(masterUom), 0, UOM_MAX));
        inboundLine.setQty(line.getStorageQty());
        inboundLine.setRemarks(StringUtils.substring(line.getMemo1(), 0, REMARKS_MAX));
        inboundLine.setBarcode(line.getBarcode());
        inboundLine.setPalletSubNo(line.getPalletSubNo());
        inboundLine.setInboundDate(line.getInboundDate());
        inboundLine.setLocCd(line.getLocCd());
        inboundLine.setZoneCd(resolveZoneCd(pallet.getWhCd(), line.getLocCd(), line.getZoneCd()));
        return inboundLine;
    }

    /**
     * 在庫情報詳細を登録する
     */
    private void insertDetail(BssGrPalletVo pallet, BssInventoryInboundLineBo line, Date now, String operator, String pgId) {
        BssInventoryDetailEntity detail = new BssInventoryDetailEntity();
        detail.setId(IdUtils.nextIdStr());
        // 在庫にはパレット番号と支番を繋いだ全番号を残す
        detail.setPalletNo(palletFullNo(pallet, line));
        detail.setBarcode(StringUtils.substring(
                firstNonBlank(line.getBarcode(), pallet.getPalletNo()), 0, BARCODE_MAX));
        detail.setWhCd(pallet.getWhCd());
        detail.setLocCd(line.getLocCd());
        detail.setClassification(pallet.getClassification());
        detail.setItemCode(line.getItemCode());
        detail.setItemName(line.getItemName());
        detail.setQty(line.getQty());
        detail.setAllocationQty(BigDecimal.ZERO);
        detail.setStatus(BssInventoryStatusEnum.PA.getCode());
        // 入庫日時と入庫担当者は、在庫明細に残す
        detail.setInDatetime(StringUtils.substring(
                resolveIoDatetime(line.getInboundDate(), now), 0, IO_DATETIME_MAX));
        detail.setInOperator(operator);
        detail.setLastStatus(BssInventoryLastStatusEnum.PO_INED.getCode());
        detail.setRemarks(line.getRemarks());
        detail.setVersion(INITIAL_VERSION);
        EntityAuditHelper.fillForInsert(detail, now, operator, pgId);
        bssInventoryMapper.insertDetail(detail);
    }

    /**
     * 在庫履歴を登録する
     */
    private void insertHistory(BssGrPalletVo pallet, BssInventoryInboundLineBo line, String zoneCd, String ioDatetime,
                               String ioOperator, String storagePeriod, Date now, String operator, String pgId) {
        BssInventoryHistoryEntity history = new BssInventoryHistoryEntity();
        history.setId(IdUtils.nextIdStr());
        history.setWhCd(pallet.getWhCd());
        history.setZoneCd(zoneCd);
        history.setLocCd(line.getLocCd());
        history.setItemCode(line.getItemCode());
        history.setItemName(line.getItemName());
        history.setUom(line.getUom());
        history.setPalletNo(palletFullNo(pallet, line));
        history.setBarcode(StringUtils.substring(line.getBarcode(), 0, BARCODE_MAX));
        history.setStatus(BssInventoryHistStatusEnum.IN.getCode());
        // パレット入庫の注文タイプ
        history.setOrderType(BssInvOrderTypeEnum.GR_PET.getCode());
        history.setStorageQty(line.getQty());
        history.setUsedQty(BigDecimal.ZERO);
        history.setLostDamagedQty(BigDecimal.ZERO);
        history.setIoDatetime(ioDatetime);
        history.setIoOperator(ioOperator);
        history.setStoragePeriod(storagePeriod);
        history.setVersion(INITIAL_VERSION);
        EntityAuditHelper.fillForInsert(history, now, operator, pgId);
        bssInventoryMapper.insertHistory(history);
    }

    /**
     * 品目マスタを品目コードで引けるようにする
     */
    private Map<String, MastItemEntity> loadItems(List<BssGrPalletDetailEntity> details) {
        List<String> itemCodes = details.stream()
                .map(BssGrPalletDetailEntity::getItemCode)
                .filter(StringUtils::isNotEmpty)
                .map(String::trim)
                .distinct()
                .collect(Collectors.toList());
        if (CollectionUtils.isEmpty(itemCodes)) {
            return new HashMap<>();
        }
        Map<String, MastItemEntity> itemMap = new HashMap<>();
        for (MastItemEntity item : bssInventoryMapper.selectItemsByCodes(itemCodes)) {
            if (item != null && StringUtils.isNotEmpty(item.getItemCode())) {
                itemMap.putIfAbsent(item.getItemCode(), item);
            }
        }
        return itemMap;
    }

    /**
     * 保管エリアは支番の値を優先し、未設定ならロケーションマスタから補う
     */
    private String resolveZoneCd(String whCd, String locCd, String zoneCd) {
        String zone = StringUtils.trimToNull(zoneCd);
        if (zone == null && StringUtils.isNotEmpty(whCd) && StringUtils.isNotEmpty(locCd)) {
            zone = StringUtils.trimToNull(bssInventoryMapper.selectZoneCd(whCd, locCd));
        }
        // 在庫履歴の保管エリアは必須のため、未設定は空文字で登録する
        return zone == null ? StringUtils.EMPTY : zone;
    }

    /**
     * 入出庫日時は画面の入庫日を使い、未入力のときは印刷時点とする
     */
    private String resolveIoDatetime(String inboundDate, Date now) {
        String value = StringUtils.trimToNull(inboundDate);
        if (value != null && value.length() <= IO_DATETIME_MAX) {
            return value;
        }
        return DateUtils.parseDateToStr(DateUtils.YYYY_MM_DD_HH_MM_SS, now);
    }

    /**
     * 在庫一覧を取得する
     */
    @Override
    public List<BssInventoryListVo> selectStockList(BssInventorySearchBo searchBo) {
        return bssInventoryMapper.selectStockList(searchBo == null ? new BssInventorySearchBo() : searchBo);
    }

    /**
     * 品目の在庫詳細を取得する
     */
    @Override
    public BssInventoryItemVo selectItemDetail(String itemCode) {
        String code = StringUtils.trimToNull(itemCode);
        if (code == null) {
            return null;
        }
        BssInventoryItemVo header = bssInventoryMapper.selectItemHeader(code);
        if (header == null) {
            return null;
        }
        List<BssInventoryPalletVo> pallets = bssInventoryMapper.selectPalletsByItemCode(code);
        header.setPallets(pallets == null ? List.of() : pallets);
        header.setHistories(groupHistories(bssInventoryMapper.selectHistoryByItemCode(code)));
        return header;
    }

    /**
     * 在庫中のパレットを返す。在庫情報詳細に無い番号はエラーにする
     */
    @Override
    public BssInventoryDetailEntity selectStockByPallet(String palletNo) {
        String trimmed = StringUtils.trim(palletNo);
        if (StringUtils.isEmpty(trimmed)) {
            throw new ServiceException(MessageUtils.message("E0003",
                    MessageUtils.message("label.palletNo")));
        }
        // スキャンはバーコードだけで在庫を引く
        List<BssInventoryDetailEntity> rows = bssInventoryMapper.selectPaDetailsByBarcode(
                trimmed, BssInventoryStatusEnum.PA.getCode());
        if (CollectionUtils.isEmpty(rows)) {
            throw new ServiceException(MessageUtils.message("E0016",
                    MessageUtils.message("label.inventoryInfo")));
        }
        BssInventoryDetailEntity matched = rows.get(0);
        for (BssInventoryDetailEntity row : rows) {
            if (trimmed.equals(StringUtils.trimToEmpty(row.getBarcode()))) {
                matched = row;
                break;
            }
        }
        // バーコードを読んだときも、画面へ返すパレット番号は全番号にする
        matched.setPalletNo(displayPalletFullNo(trimmed, matched));
        return matched;
    }

    /**
     * パレット全番号から、ヘッダのパレット番号を取り出す
     */
    private String headerPalletNo(String palletFullNo) {
        String value = StringUtils.trimToEmpty(palletFullNo);
        if (value.matches(".*-\\d{2}$")) {
            String header = value.replaceFirst("-\\d{2}$", "");
            if (bssGrPalletMapper.countByPalletNo(header) > 0) {
                return header;
            }
        }
        return value;
    }

    /**
     * パレット全番号から支番を取り出す
     */
    private String palletSubNo(String palletFullNo) {
        String value = StringUtils.trimToEmpty(palletFullNo);
        String header = headerPalletNo(value);
        if (header.equals(value) || !value.startsWith(header + "-")) {
            return value;
        }
        return value.substring(header.length() + 1);
    }

    /**
     * 在庫画面に出すパレット番号。支番が分かるときは全番号にする
     */
    private String displayPalletFullNo(String scanned, BssInventoryDetailEntity row) {
        String stored = StringUtils.trimToEmpty(row.getPalletNo());
        String header = bssGrPalletMapper.selectPalletNoByBarcode(scanned);
        if (StringUtils.isEmpty(header) && stored.matches(".*-\\d{3}$")) {
            header = stored;
        }
        if (StringUtils.isEmpty(header) && scanned.matches(".*-\\d{2}$")) {
            String candidate = scanned.replaceFirst("-\\d{2}$", "");
            if (bssGrPalletMapper.countByPalletNo(candidate) > 0) {
                header = candidate;
            }
        }
        if (StringUtils.isNotEmpty(header)) {
            List<BssGrPalletDetailEntity> details = bssGrPalletMapper.selectDetailsByPalletNos(List.of(header));
            if (details != null) {
                for (BssGrPalletDetailEntity detail : details) {
                    String fullNo = externalWarehouseCommonService.formatPalletFullNo(header, detail.getPalletSubNo());
                    if (scanned.equals(StringUtils.trimToEmpty(detail.getBarcode())) || scanned.equals(fullNo)
                            || stored.equals(fullNo)) {
                        return fullNo;
                    }
                }
            }
        }
        return stored;
    }

    /**
     * パレット全番号で在庫中の明細を返す
     */
    private BssInventoryDetailEntity selectStockByPalletFullNo(String palletNo) {
        String trimmed = StringUtils.trim(palletNo);
        if (StringUtils.isEmpty(trimmed)) {
            throw new ServiceException(MessageUtils.message("E0003",
                    MessageUtils.message("label.palletNo")));
        }
        List<BssInventoryDetailEntity> rows = bssInventoryMapper.selectPaDetailsByPalletNo(
                trimmed, BssInventoryStatusEnum.PA.getCode());
        if (CollectionUtils.isEmpty(rows)) {
            throw new ServiceException(MessageUtils.message("E0016",
                    MessageUtils.message("label.inventoryInfo")));
        }
        return rows.get(0);
    }

    /**
     * ロケ番の存在を確認したあと、現在の倉庫と在庫ロケを確認する
     */
    @Override
    public MastLocationEntity selectStockByPalletLocation(String palletNo, String locCd) {
        // 画面に出ているパレット全番号で在庫を引く。スキャン時のバーコード検索とは分ける
        BssInventoryDetailEntity stock = selectStockByPalletFullNo(palletNo);
        // 先にロケーションマスタへ存在するか確認する
        List<MastLocationEntity> locations = mastLocationService.selectExistingLocations(locCd);
        String scanned = StringUtils.trim(locCd);
        // パレットの倉庫に属するロケだけを移動先にする
        String warehouseCode = StringUtils.trimToEmpty(stock.getWhCd());
        MastLocationEntity matched = null;
        for (MastLocationEntity location : locations) {
            if (warehouseCode.equals(StringUtils.trimToEmpty(location.getWhCd()))) {
                matched = location;
                break;
            }
        }
        if (matched == null) {
            String warehouseName = StringUtils.trimToNull(bssInventoryMapper.selectWarehouseName(stock.getWhCd()));
            if (warehouseName == null) {
                warehouseName = warehouseCode;
            }
            throw new ServiceException(MessageUtils.message("E0079", warehouseName));
        }
        // パレット読取時の在庫ロケと同じロケへは移動しない
        if (scanned.equals(StringUtils.trimToEmpty(stock.getLocCd()))) {
            throw new ServiceException(MessageUtils.message("E0080"));
        }
        return matched;
    }

    /**
     * 倉庫内移動を確定する。在庫とパレットのロケを移動先へ変え、在庫履歴を残す
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmInternalMove(String palletNo, String locCd) {
        MastLocationEntity location = selectStockByPalletLocation(palletNo, locCd);
        String trimmedPalletNo = StringUtils.trim(palletNo);
        List<BssInventoryDetailEntity> rows = bssInventoryMapper.selectPaDetailsByPalletNo(
                trimmedPalletNo, BssInventoryStatusEnum.PA.getCode());
        if (CollectionUtils.isEmpty(rows)) {
            throw new ServiceException(MessageUtils.message("E0016",
                    MessageUtils.message("label.inventoryInfo")));
        }

        Date now = new Date();
        String username = SecurityUtils.getLoginUser().getUsername();
        String operator = StringUtils.substring(username, 0, OPERATOR_MAX);
        String ioOperator = StringUtils.substring(username, 0, IO_OPERATOR_MAX);
        String ioDatetime = DateUtils.parseDateToStr(DateUtils.YYYY_MM_DD_HH_MM_SS, now);
        String zoneCd = StringUtils.trimToNull(location.getZoneCd());
        if (zoneCd == null) {
            zoneCd = StringUtils.trimToNull(bssInventoryMapper.selectZoneCd(location.getWhCd(), location.getLocCd()));
        }
        String historyZone = zoneCd == null ? StringUtils.EMPTY : zoneCd;

        // 在庫中の明細を、読み取ったロケへまとめて移す
        int updated = bssInventoryMapper.updateLocationByPallet(
                trimmedPalletNo, location.getLocCd(), BssInventoryStatusEnum.PA.getCode(),
                operator, PG_ID_INTERNAL_MOVE);
        if (updated == 0) {
            throw new ServiceException(MessageUtils.message("E0007"));
        }

        // 移動した支番の庫区とロケを明細へ残す
        BssGrPalletDetailEntity palletDetail = new BssGrPalletDetailEntity();
        palletDetail.setPalletNo(headerPalletNo(trimmedPalletNo));
        palletDetail.setPalletSubNo(palletSubNo(trimmedPalletNo));
        palletDetail.setLocCd(location.getLocCd());
        palletDetail.setZoneCd(historyZone);
        palletDetail.setUpdateTime(now);
        palletDetail.setUpdateBy(operator);
        palletDetail.setUpdatePgId(PG_ID_INTERNAL_MOVE);
        bssGrPalletMapper.updateDetailPlace(palletDetail);

        Map<String, MastItemEntity> itemMap = loadItemsByCodes(rows);
        for (BssInventoryDetailEntity row : rows) {
            insertInternalMoveHistory(row, location, historyZone, itemMap, ioDatetime, ioOperator, now, operator);
        }
    }

    /**
     * 庫内移動の在庫履歴を登録する
     */
    private void insertInternalMoveHistory(BssInventoryDetailEntity row, MastLocationEntity location, String zoneCd,
                                           Map<String, MastItemEntity> itemMap, String ioDatetime, String ioOperator,
                                           Date now, String operator) {
        MastItemEntity item = itemMap.get(row.getItemCode());
        String itemName = firstNonBlank(row.getItemName(), item == null ? null : item.getItemName(), row.getItemCode());
        String uom = item == null ? null : item.getPrztic();
        BssInventoryHistoryEntity history = new BssInventoryHistoryEntity();
        history.setId(IdUtils.nextIdStr());
        history.setWhCd(StringUtils.defaultString(row.getWhCd()));
        history.setZoneCd(zoneCd);
        history.setLocCd(location.getLocCd());
        history.setOrderType(BssInvOrderTypeEnum.SK_MOVE.getCode());
        history.setItemCode(row.getItemCode());
        history.setItemName(StringUtils.substring(itemName, 0, ITEM_NAME_MAX));
        history.setUom(StringUtils.substring(StringUtils.trimToNull(uom), 0, UOM_MAX));
        history.setPalletNo(row.getPalletNo());
        history.setBarcode(row.getBarcode());
        history.setStatus(BssInventoryHistStatusEnum.TF.getCode());
        history.setStorageQty(row.getQty() == null ? BigDecimal.ZERO : row.getQty());
        history.setUsedQty(BigDecimal.ZERO);
        history.setLostDamagedQty(BigDecimal.ZERO);
        history.setTransferDatetime(ioDatetime);
        history.setIoDatetime(ioDatetime);
        history.setIoOperator(ioOperator);
        history.setVersion(INITIAL_VERSION);
        EntityAuditHelper.fillForInsert(history, now, operator, PG_ID_INTERNAL_MOVE);
        bssInventoryMapper.insertHistory(history);
    }

    /**
     * 入庫する支番のパレット全番号を作る
     */
    private String palletFullNo(BssGrPalletVo pallet, BssInventoryInboundLineBo line) {
        return externalWarehouseCommonService.formatPalletFullNo(pallet.getPalletNo(), line.getPalletSubNo());
    }

    /**
     * 品目マスタを在庫明細の品目コードで引けるようにする
     */
    private Map<String, MastItemEntity> loadItemsByCodes(List<BssInventoryDetailEntity> rows) {
        List<BssGrPalletDetailEntity> details = new ArrayList<>();
        for (BssInventoryDetailEntity row : rows) {
            BssGrPalletDetailEntity detail = new BssGrPalletDetailEntity();
            detail.setItemCode(row.getItemCode());
            details.add(detail);
        }
        return loadItems(details);
    }

    /**
     * ロケ番の在庫詳細を取得する
     */
    @Override
    public BssInventoryLocationVo selectLocationDetail(String whCd, String locCd) {
        String warehouseCode = StringUtils.trimToNull(whCd);
        String locationCode = StringUtils.trimToNull(locCd);
        if (warehouseCode == null || locationCode == null) {
            return null;
        }
        BssInventoryLocationVo header = bssInventoryMapper.selectLocationHeader(warehouseCode, locationCode);
        if (header == null) {
            return null;
        }
        header.setPallets(groupLocationPallets(bssInventoryMapper.selectLocationLines(warehouseCode, locationCode)));
        return header;
    }

    /**
     * 移動履歴をパレット番号ごとにまとめる
     */
    private List<BssInventoryHistoryGroupVo> groupHistories(List<BssInventoryHistoryFlatVo> rows) {
        if (CollectionUtils.isEmpty(rows)) {
            return List.of();
        }
        Map<String, BssInventoryHistoryGroupVo> groups = new LinkedHashMap<>();
        for (BssInventoryHistoryFlatVo row : rows) {
            String key = StringUtils.defaultString(row.getPalletNo());
            BssInventoryHistoryGroupVo group = groups.computeIfAbsent(key, ignored -> {
                BssInventoryHistoryGroupVo created = new BssInventoryHistoryGroupVo();
                created.setPalletNo(row.getPalletNo());
                created.setStoragePeriod(row.getStoragePeriod());
                created.setPlace(row.getPlace());
                created.setRows(new ArrayList<>());
                return created;
            });
            BssInventoryHistoryRowVo line = new BssInventoryHistoryRowVo();
            line.setId(row.getId());
            line.setOrderType(row.getOrderType());
            line.setStatus(row.getStatus());
            line.setWarehouse(row.getWarehouse());
            line.setQuantity(row.getQuantity());
            line.setUsedQty(row.getUsedQty());
            line.setLostQty(row.getLostQty());
            line.setMoveAt(row.getMoveAt());
            line.setRequestNo(row.getRequestNo());
            line.setRequestAt(row.getRequestAt());
            line.setRequester(row.getRequester());
            line.setUpdatedAt(row.getUpdatedAt());
            line.setUpdater(row.getUpdater());
            group.getRows().add(line);
        }
        return new ArrayList<>(groups.values());
    }

    /**
     * ロケ番の在庫をパレット番号ごとにまとめる
     */
    private List<BssInventoryLocationPalletVo> groupLocationPallets(List<BssInventoryLocationFlatVo> rows) {
        if (CollectionUtils.isEmpty(rows)) {
            return List.of();
        }
        Map<String, BssInventoryLocationPalletVo> groups = new LinkedHashMap<>();
        for (BssInventoryLocationFlatVo row : rows) {
            String key = StringUtils.defaultString(row.getPalletNo());
            BssInventoryLocationPalletVo group = groups.computeIfAbsent(key, ignored -> {
                BssInventoryLocationPalletVo created = new BssInventoryLocationPalletVo();
                created.setPalletNo(row.getPalletNo());
                created.setStoragePeriod(row.getStoragePeriod());
                created.setItems(new ArrayList<>());
                return created;
            });
            BssInventoryLocationItemVo item = new BssInventoryLocationItemVo();
            item.setId(row.getId());
            item.setItemCode(row.getItemCode());
            item.setItemName(row.getItemName());
            item.setStorageType(row.getStorageType());
            item.setQuantity(row.getQuantity());
            item.setUsable(row.getUsable());
            group.getItems().add(item);
        }
        return new ArrayList<>(groups.values());
    }

    /**
     * 先に値が入っている文字列を返す
     */
    private static String firstNonBlank(String... values) {
        if (values == null) {
            return null;
        }
        for (String value : values) {
            String trimmed = StringUtils.trimToNull(value);
            if (trimmed != null) {
                return trimmed;
            }
        }
        return null;
    }
}
