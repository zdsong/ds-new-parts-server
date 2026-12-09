package jp.nasta.pms.externalwarehouse.biz.service.impl;

import jp.nasta.pms.common.biz.domain.entity.BssGrPalletDetailEntity;
import jp.nasta.pms.common.biz.domain.entity.BssInventoryDetailEntity;
import jp.nasta.pms.common.biz.domain.entity.BssInventoryHistoryEntity;
import jp.nasta.pms.common.biz.domain.entity.BssTransferEntity;
import jp.nasta.pms.common.biz.domain.entity.MastItemEntity;
import jp.nasta.pms.common.biz.enums.*;
import jp.nasta.pms.common.biz.service.IExternalWarehouseCommonService;
import jp.nasta.pms.common.biz.utils.EntityAuditHelper;
import jp.nasta.pms.common.core.service.ISysRangedSeqService;
import jp.nasta.pms.common.exception.ServiceException;
import jp.nasta.pms.common.utils.DateUtils;
import jp.nasta.pms.common.utils.MessageUtils;
import jp.nasta.pms.common.utils.SecurityUtils;
import jp.nasta.pms.common.utils.StringUtils;
import jp.nasta.pms.common.utils.uuid.IdUtils;
import jp.nasta.pms.externalwarehouse.biz.domain.bo.BssMoveCompleteBo;
import jp.nasta.pms.externalwarehouse.biz.domain.bo.BssMoveCancelBo;
import jp.nasta.pms.externalwarehouse.biz.domain.bo.BssMoveDeleteBo;
import jp.nasta.pms.externalwarehouse.biz.domain.bo.BssTransferCandidateSearchBo;
import jp.nasta.pms.externalwarehouse.biz.domain.bo.BssTransferOrderBo;
import jp.nasta.pms.externalwarehouse.biz.domain.bo.BssTransferOrderDetailBo;
import jp.nasta.pms.externalwarehouse.biz.domain.bo.BssTransferSearchBo;
import jp.nasta.pms.externalwarehouse.biz.domain.vo.BssOutboundLineVo;
import jp.nasta.pms.externalwarehouse.biz.domain.vo.BssMoveDetailLineVo;
import jp.nasta.pms.externalwarehouse.biz.domain.vo.BssMoveDetailVo;
import jp.nasta.pms.externalwarehouse.biz.domain.vo.BssTransferCandidateVo;
import jp.nasta.pms.externalwarehouse.biz.domain.vo.BssTransferDetailVo;
import jp.nasta.pms.externalwarehouse.biz.domain.vo.BssTransferItemVo;
import jp.nasta.pms.externalwarehouse.biz.domain.vo.BssTransferListVo;
import jp.nasta.pms.externalwarehouse.biz.mapper.BssInventoryMapper;
import jp.nasta.pms.externalwarehouse.biz.mapper.BssGrPalletMapper;
import jp.nasta.pms.externalwarehouse.biz.mapper.BssTransferMapper;
import jp.nasta.pms.externalwarehouse.biz.mapper.BssTransferOrderMapper;
import jp.nasta.pms.externalwarehouse.biz.service.IBssTransferOrderService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 移動依頼 Service業務処理
 */
@Service
public class BssTransferOrderServiceImpl implements IBssTransferOrderService {

    /**
     * 移動依頼番号の接頭辞（出庫）
     */
    private static final String REQUEST_NO_PREFIX = "O";

    /**
     * 移動依頼番号の採番キー
     */
    private static final String SEQ_KEY_TRANSFER_REQUEST = "transfer_request";

    /**
     * 登録プログラムＩＤ：移動依頼（出庫）
     */
    private static final String PG_ID_CREATE = ExternalWarehousePgIdEnum.P401.getCode();

    /**
     * 更新プログラムＩＤ：移動依頼（出庫）詳細
     */
    private static final String PG_ID_DETAIL = ExternalWarehousePgIdEnum.P404.getCode();

    /**
     * 登録プログラムＩＤ：移動完了取消（P407）
     */
    private static final String PG_ID_CANCEL = ExternalWarehousePgIdEnum.P407.getCode();

    /**
     * 登録プログラムＩＤ：ロケ入庫登録（SP401）
     */
    private static final String PG_ID_RECEIVE = ExternalWarehousePgIdEnum.SP401.getCode();

    /**
     * 登録プログラムＩＤ：ロケ出庫登録（SP501）
     */
    private static final String PG_ID_OUTBOUND = ExternalWarehousePgIdEnum.SP501.getCode();

    @Autowired
    private BssTransferOrderMapper bssTransferOrderMapper;

    @Autowired
    private BssTransferMapper bssTransferMapper;

    @Autowired
    private BssInventoryMapper bssInventoryMapper;

    @Autowired
    private BssGrPalletMapper bssGrPalletMapper;

    @Autowired
    private ISysRangedSeqService sysRangedSeqService;

    @Autowired
    private IExternalWarehouseCommonService externalWarehouseCommonService;

    /**
     * 移動依頼一覧を取得する
     */
    @Override
    public List<BssTransferListVo> selectTransferList(BssTransferSearchBo searchBo) {
        BssTransferSearchBo condition = searchBo == null ? new BssTransferSearchBo() : searchBo;
        condition.setStatuses(splitStatusCodes(condition.getStatusCodes()));
        List<BssTransferListVo> rows = bssTransferOrderMapper.selectTransferList(condition);
        if (CollectionUtils.isEmpty(rows)) {
            return List.of();
        }
        List<String> requestNos = rows.stream().map(BssTransferListVo::getRequestNo).toList();
        Map<String, List<BssTransferItemVo>> itemsByRequestNo = new LinkedHashMap<>();
        for (BssTransferItemVo item : bssTransferOrderMapper.selectItemsByRequestNos(requestNos)) {
            itemsByRequestNo.computeIfAbsent(item.getRequestNo(), ignored -> new ArrayList<>()).add(item);
        }
        for (BssTransferListVo row : rows) {
            row.setItems(itemsByRequestNo.getOrDefault(row.getRequestNo(), List.of()));
        }
        return rows;
    }

    /**
     * 移動依頼（出庫）の対象となる在庫明細を取得する
     */
    @Override
    public List<BssTransferCandidateVo> selectTransferCandidates(BssTransferCandidateSearchBo searchBo) {
        BssTransferCandidateSearchBo condition =
                searchBo == null ? new BssTransferCandidateSearchBo() : searchBo;
        // 移動依頼の対象は在庫状況が在庫の明細のみ
        condition.setStatus(BssInventoryStatusEnum.PA.getCode());
        condition.setClassifications(splitStatusCodes(condition.getClassificationCodes()));
        return bssTransferOrderMapper.selectTransferCandidates(condition);
    }

    /**
     * 移動依頼を登録する
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public String insertTransferOrder(BssTransferOrderBo bo) {
        if (bo == null || CollectionUtils.isEmpty(bo.getDetails())) {
            throw new ServiceException(MessageUtils.message("E0070"));
        }
        if (StringUtils.isEmpty(bo.getDestWhCd())) {
            throw new ServiceException(MessageUtils.message("E0023",
                    MessageUtils.message("label.warehouse")));
        }
        // 移動先ロケは未入力でも登録できる
        // 使用数・紛失／破損数・破棄数の合計は保管数を超えない
        validateDetailQuantities(bo.getSourceWhCd(), bo.getDetails());

        String username = SecurityUtils.getLoginUser().getUsername();
        String today = DateUtils.dateTime(new java.util.Date());
        String requestNo = generateRequestNo();

        bo.setId(IdUtils.nextIdStr());
        bo.setRequestNo(requestNo);
        // 登録直後の移動状況は移動依頼
        bo.setStatus(BssTransferStatusEnum.TF.getCode());
        bo.setTransferDate(today);
        bo.setRegistrationDate(today);
        bo.setRegisteredBy(username);
        if (StringUtils.isEmpty(bo.getRequester())) {
            bo.setRequester(username);
        }
        bo.setCreatePgId(PG_ID_CREATE);
        bssTransferOrderMapper.insertTransferOrder(bo);

        List<BssTransferOrderDetailBo> details = bo.getDetails();
        for (int index = 0; index < details.size(); index++) {
            BssTransferOrderDetailBo detail = details.get(index);
            detail.setId(IdUtils.nextIdStr());
            detail.setTransferRequestNo(requestNo);
            detail.setDetailNo(index + 1);
            detail.setStatus(BssTransferStatusEnum.TF.getCode());
            detail.setCreateBy(username);
            detail.setCreatePgId(PG_ID_CREATE);
            // 在庫のパレット全番号とバーコードを明細へ写す
            fillPalletIdentity(detail);
        }
        bssTransferOrderMapper.insertTransferOrderDetails(details);
        return requestNo;
    }

    /**
     * 移動依頼詳細を取得する
     */
    @Override
    public BssTransferDetailVo selectTransferDetail(String requestNo) {
        if (StringUtils.isEmpty(requestNo)) {
            return null;
        }
        BssTransferDetailVo detail = bssTransferOrderMapper.selectTransferDetailByRequestNo(requestNo);
        if (detail == null) {
            return null;
        }
        detail.setDetails(bssTransferOrderMapper.selectTransferDetailLines(requestNo));
        return detail;
    }

    /**
     * 移動依頼を更新する（ヘッダ・明細の移動数）
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateTransferOrder(BssTransferOrderBo bo) {
        if (bo == null || StringUtils.isEmpty(bo.getRequestNo())) {
            throw new ServiceException(MessageUtils.message("E0029",
                    MessageUtils.message("label.transferRequestNo")));
        }
        // 移動依頼（TF）以外は更新できない。明細が空のときは削除を案内する
        BssTransferDetailVo current = requireOpenTransferOrder(bo.getRequestNo());
        if (StringUtils.isEmpty(bo.getDestWhCd())) {
            throw new ServiceException(MessageUtils.message("E0023",
                    MessageUtils.message("label.warehouse")));
        }
        if (CollectionUtils.isEmpty(bo.getDetails())) {
            throw new ServiceException(MessageUtils.message("E0082"));
        }
        // 使用数・紛失／破損数・破棄数の合計は保管数を超えない
        // 更新時の移動元は、登録済みの依頼の倉庫。別倉庫の在庫は追加できない
        validateDetailQuantities(current.getSourceWhCd(), bo.getDetails());

        String username = SecurityUtils.getLoginUser().getUsername();
        bo.setUpdateBy(username);
        bo.setUpdatePgId(PG_ID_CREATE);
        // ヘッダのバージョンが画面表示時と違う場合は、他ユーザーの更新として扱う
        if (bo.getVersion() == null || bssTransferOrderMapper.updateTransferOrder(bo) == 0) {
            throw new ServiceException(MessageUtils.message("E0007"));
        }

        int maxDetailNo = bssTransferOrderMapper.selectMaxDetailNo(bo.getRequestNo());
        List<BssTransferOrderDetailBo> inserts = new ArrayList<>();
        List<Integer> keepDetailNos = new ArrayList<>();
        for (BssTransferOrderDetailBo detail : bo.getDetails()) {
            if (detail.getDetailNo() == null) {
                // 画面で追加された明細は新しい明細番号で登録する
                detail.setId(IdUtils.nextIdStr());
                detail.setTransferRequestNo(bo.getRequestNo());
                detail.setDetailNo(++maxDetailNo);
                detail.setStatus(BssTransferStatusEnum.TF.getCode());
                detail.setCreateBy(username);
                detail.setCreatePgId(PG_ID_CREATE);
                fillPalletIdentity(detail);
                inserts.add(detail);
            } else {
                // 既存明細は移動数を更新する。バージョン不一致は他ユーザーの更新
                detail.setTransferRequestNo(bo.getRequestNo());
                detail.setUpdateBy(username);
                detail.setUpdatePgId(PG_ID_CREATE);
                if (detail.getVersion() == null
                        || bssTransferOrderMapper.updateTransferOrderDetail(detail) == 0) {
                    throw new ServiceException(MessageUtils.message("E0007"));
                }
            }
            keepDetailNos.add(detail.getDetailNo());
        }
        if (!inserts.isEmpty()) {
            bssTransferOrderMapper.insertTransferOrderDetails(inserts);
        }
        // 画面から削除された明細は物理削除する
        bssTransferOrderMapper.deleteTransferOrderDetails(
                bo.getRequestNo(), keepDetailNos, username, PG_ID_CREATE);
    }

    /**
     * 移動依頼を削除する。移動依頼（TF）のときだけ、ヘッダと明細を物理削除する
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteTransferOrder(String requestNo) {
        requireOpenTransferOrder(requestNo);
        // 明細を先に消し、残ったヘッダを消す
        bssTransferOrderMapper.deleteTransferOrderDetailsByRequestNo(requestNo);
        int rows = bssTransferOrderMapper.deleteTransferOrder(requestNo);
        if (rows == 0) {
            throw new ServiceException(MessageUtils.message("E0016",
                    MessageUtils.message("label.transferRequest")));
        }
    }

    /**
     * 移動依頼（TF）のヘッダを取得する。それ以外の状態は更新・削除できない
     */
    private BssTransferDetailVo requireOpenTransferOrder(String requestNo) {
        if (StringUtils.isEmpty(requestNo)) {
            throw new ServiceException(MessageUtils.message("E0029",
                    MessageUtils.message("label.transferRequestNo")));
        }
        BssTransferDetailVo current = bssTransferOrderMapper.selectTransferDetailByRequestNo(requestNo);
        if (current == null) {
            throw new ServiceException(MessageUtils.message("E0016",
                    MessageUtils.message("label.transferRequest")));
        }
        if (!BssTransferStatusEnum.TF.getCode().equals(current.getStatus())) {
            throw new ServiceException(MessageUtils.message("E0081"));
        }
        return current;
    }

    /**
     * 移動情報詳細を取得する
     */
    @Override
    public BssMoveDetailVo selectMoveDetail(String transferNo) {
        if (StringUtils.isEmpty(transferNo)) {
            return null;
        }
        BssMoveDetailVo detail = bssTransferMapper.selectMoveDetail(transferNo,
                BssTransferStatusEnum.TF_P.getCode(), MessageUtils.message("label.moveRegistered"));
        if (detail == null) {
            return null;
        }
        detail.setDetails(bssTransferMapper.selectMoveDetailLines(transferNo));
        return detail;
    }

    /**
     * パレット番号から移動登録済みの移動情報を取得する（SP401 読取）
     */
    @Override
    public BssMoveDetailVo selectReceiveMove(String palletNo) {
        if (StringUtils.isEmpty(palletNo)) {
            return null;
        }
        String transferNo = bssTransferMapper.selectPendingTransferNoByPalletNo(
                resolvePalletNo(palletNo), BssTransferStatusEnum.TF_P.getCode());
        if (StringUtils.isEmpty(transferNo)) {
            return null;
        }
        return selectMoveDetail(transferNo);
    }

    /**
     * 移動完了を行う（SP401）。
     * 移動先パレットの在庫が移動明細と一致する場合は倉庫・ロケ番だけを更新し、
     * 一致しない場合は移動先の在庫を新規登録して移動元の数量・引当数量を減らす。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void completeMove(BssMoveCompleteBo bo) {
        if (bo == null || StringUtils.isEmpty(bo.getTransferNo())) {
            throw new ServiceException(MessageUtils.message("E0029",
                    MessageUtils.message("label.transferNo")));
        }
        if (StringUtils.isEmpty(bo.getDestinationWhCd())) {
            throw new ServiceException(MessageUtils.message("E0023",
                    MessageUtils.message("label.warehouse")));
        }
        if (StringUtils.isEmpty(bo.getDestinationLocCd())) {
            throw new ServiceException(MessageUtils.message("E0023",
                    MessageUtils.message("label.locationCd")));
        }

        // 同時操作を防ぐため移動管理を排他ロックする
        BssTransferEntity lockedTransfer = bssTransferMapper
                .selectTransferForUpdate(bo.getTransferNo());
        if (lockedTransfer == null) {
            throw new ServiceException(MessageUtils.message("E0016",
                    MessageUtils.message("label.transfer")));
        }
        if (!BssTransferStatusEnum.TF_P.getCode().equals(lockedTransfer.getStatus())) {
            throw new ServiceException(MessageUtils.message("E0007"));
        }
        BssMoveDetailVo move = selectMoveDetail(bo.getTransferNo());
        if (move == null) {
            throw new ServiceException(MessageUtils.message("E0016",
                    MessageUtils.message("label.transfer")));
        }
        List<BssMoveDetailLineVo> lines = bssTransferMapper.selectMoveDetailLines(bo.getTransferNo());
        if (CollectionUtils.isEmpty(lines)) {
            throw new ServiceException(MessageUtils.message("E0070"));
        }

        // 移動先パレットは明細で共通のはず
        Set<String> destPalletNos = lines.stream()
                .map(BssMoveDetailLineVo::getDestPalletNo)
                .filter(StringUtils::isNotEmpty)
                .collect(Collectors.toSet());
        if (destPalletNos.size() != 1) {
            throw new ServiceException(MessageUtils.message("E0016",
                    MessageUtils.message("label.palletNo")));
        }
        String destPalletNo = destPalletNos.iterator().next();

        Date now = new Date();
        String username = SecurityUtils.getLoginUser().getUsername();
        String completedAt = DateUtils.parseDateToStr(DateUtils.YYYY_MM_DD_HH_MM_SS, now);

        // 移動先パレットの在庫が明細と完全に一致するか判定する
        List<BssInventoryDetailEntity> destStock = bssInventoryMapper
                .selectPaDetailsByPalletNo(destPalletNo, BssInventoryStatusEnum.PA.getCode());
        if (isSamePalletInventory(lines, destStock)) {
            // 同じパレット・同じ品目・同じ数量のため、倉庫とロケ番だけを移動先へ変更する
            for (BssInventoryDetailEntity stock : destStock) {
                bssInventoryMapper.updateReceivedInventory(stock.getId(),
                        bo.getDestinationWhCd(), bo.getDestinationLocCd(),
                        BssInventoryLastStatusEnum.TF_INED.getCode(), username, PG_ID_RECEIVE);
            }
        } else {
            // パレット番号が異なるため、移動先の在庫を新規登録し、移動元の数量を減らす
            for (BssMoveDetailLineVo line : lines) {
                if (StringUtils.isNotEmpty(line.getInventoryDetailId())) {
                    bssInventoryMapper.decreaseInventoryForReceived(line.getInventoryDetailId(),
                            line.getMoveQty(), username, PG_ID_RECEIVE);
                    // 移動元の数量が 0 になった明細は物理削除する
                    bssInventoryMapper.deleteInventoryIfEmpty(line.getInventoryDetailId());
                }
                BssInventoryDetailEntity received = new BssInventoryDetailEntity();
                received.setId(IdUtils.nextIdStr());
                received.setPalletNo(resolvePalletFullNo(destPalletNo, line.getItemCode()));
                received.setBarcode(resolveDetailBarcode(resolvePalletNo(destPalletNo), line.getItemCode()));
                received.setWhCd(bo.getDestinationWhCd());
                received.setLocCd(bo.getDestinationLocCd());
                received.setClassification(line.getClassificationCode());
                received.setItemCode(line.getItemCode());
                received.setItemName(line.getItemName());
                received.setQty(line.getMoveQty());
                received.setAllocationQty(BigDecimal.ZERO);
                received.setStatus(BssInventoryStatusEnum.PA.getCode());
                // 移動先へ新しく置いた在庫の入庫日時と担当者
                received.setInDatetime(StringUtils.substring(completedAt, 0, 20));
                received.setInOperator(StringUtils.substring(username, 0, 20));
                received.setLastStatus(BssInventoryLastStatusEnum.TF_INED.getCode());
                received.setVersion(1);
                EntityAuditHelper.fillForInsert(received, now, username, PG_ID_RECEIVE);
                bssInventoryMapper.insertDetail(received);
            }
        }

        int rows = bssTransferMapper.updateTransferCompleted(bo.getTransferNo(),
                BssTransferStatusEnum.TF_F.getCode(), BssTransferStatusEnum.TF_P.getCode(),
                StringUtils.trimToNull(bo.getCompletionMemo()), username, completedAt,
                username, PG_ID_RECEIVE);
        if (rows == 0) {
            throw new ServiceException(MessageUtils.message("E0007"));
        }
        bssTransferMapper.updateTransferDetailStatus(bo.getTransferNo(),
                BssTransferStatusEnum.TF_F.getCode(), username, PG_ID_RECEIVE);

        // 移動完了の在庫履歴を登録する
        insertCompleteMoveHistory(bo.getTransferNo(), lines, destPalletNo, bo.getDestinationWhCd(),
                bo.getDestinationLocCd(), completedAt, now, username);
    }

    /**
     * 移動完了の在庫履歴（移動完了）を登録する
     */
    private void insertCompleteMoveHistory(String transferNo, List<BssMoveDetailLineVo> lines,
                                           String destPalletNo, String destWhCd, String destLocCd,
                                           String completedAt, Date now, String username) {
        // 移動登録時の在庫履歴から保管区分・移動依頼情報を引き継ぐ
        List<BssInventoryHistoryEntity> plannedHistories = bssInventoryMapper
                .selectPlannedHistoryByTransferNo(transferNo,
                        BssInventoryHistStatusEnum.TF_P.getCode());
        Map<String, BssInventoryHistoryEntity> plannedMap = plannedHistories.stream()
                .collect(Collectors.toMap(BssInventoryHistoryEntity::getItemCode, h -> h, (a, b) -> a));
        String zoneCd = StringUtils.trimToNull(bssInventoryMapper.selectZoneCd(destWhCd, destLocCd));
        for (BssMoveDetailLineVo line : lines) {
            BssInventoryHistoryEntity planned = plannedMap.get(line.getItemCode());
            BssInventoryHistoryEntity history = new BssInventoryHistoryEntity();
            history.setId(IdUtils.nextIdStr());
            history.setWhCd(destWhCd);
            // 保管エリアは必須のため、未設定は空文字で登録する
            history.setZoneCd(zoneCd == null ? StringUtils.EMPTY : zoneCd);
            history.setLocCd(destLocCd);
            history.setItemCode(line.getItemCode());
            history.setItemName(line.getItemName());
            history.setUom(planned == null ? null : planned.getUom());
            history.setPalletNo(resolvePalletFullNo(destPalletNo, line.getItemCode()));
            history.setBarcode(resolveDetailBarcode(resolvePalletNo(destPalletNo), line.getItemCode()));
            history.setStatus(BssInventoryHistStatusEnum.TF.getCode());
            // 移動依頼の完了は出庫と同じ注文タイプを引き継ぐ
            history.setOrderType(planned == null || StringUtils.isEmpty(planned.getOrderType())
                    ? BssInvOrderTypeEnum.TR_OUT.getCode()
                    : planned.getOrderType());
            history.setStorageQty(line.getMoveQty() == null ? BigDecimal.ZERO : line.getMoveQty());
            history.setUsedQty(line.getMoveQty() == null ? BigDecimal.ZERO : line.getMoveQty());
            history.setLostDamagedQty(BigDecimal.ZERO);
            // 移動完了日時は移動日時と入出庫日時に記録する
            history.setTransferDatetime(completedAt);
            history.setTransferNo(transferNo);
            history.setIoDatetime(completedAt);
            history.setIoOperator(username);
            if (planned != null) {
                history.setTransferRequestNo(planned.getTransferRequestNo());
                history.setRequestDatetime(planned.getRequestDatetime());
                history.setRequester(planned.getRequester());
            }
            history.setVersion(1);
            EntityAuditHelper.fillForInsert(history, now, username, PG_ID_RECEIVE);
            bssInventoryMapper.insertHistory(history);
        }
    }

    /**
     * 移動完了取消を行う（P407）。
     * 移動完了時に更新した在庫を移動登録直後の状態へ戻し、
     * 移動管理を移動登録済（TF_P）へ戻す。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelMove(BssMoveCancelBo bo) {
        if (bo == null || StringUtils.isEmpty(bo.getTransferNo())) {
            throw new ServiceException(MessageUtils.message("E0029",
                    MessageUtils.message("label.transferNo")));
        }

        // 同時操作を防ぐため移動管理を排他ロックする
        BssTransferEntity lockedTransfer = bssTransferMapper
                .selectTransferForUpdate(bo.getTransferNo());
        if (lockedTransfer == null) {
            throw new ServiceException(MessageUtils.message("E0016",
                    MessageUtils.message("label.transfer")));
        }
        if (!BssTransferStatusEnum.TF_F.getCode().equals(lockedTransfer.getStatus())) {
            throw new ServiceException(MessageUtils.message("E0007"));
        }
        BssMoveDetailVo move = selectMoveDetail(bo.getTransferNo());
        if (move == null) {
            throw new ServiceException(MessageUtils.message("E0016",
                    MessageUtils.message("label.transfer")));
        }
        List<BssMoveDetailLineVo> lines = bssTransferMapper.selectMoveDetailLines(bo.getTransferNo());
        if (CollectionUtils.isEmpty(lines)) {
            throw new ServiceException(MessageUtils.message("E0070"));
        }

        Date now = new Date();
        String username = SecurityUtils.getLoginUser().getUsername();
        for (BssMoveDetailLineVo line : lines) {
            String inventoryDetailId = line.getInventoryDetailId();
            if (StringUtils.isEmpty(inventoryDetailId)) {
                continue;
            }
            String destPalletNo = line.getDestPalletNo();
            String sourceLocCd = bssTransferMapper.selectMoveSourceLocCd(
                    bo.getTransferNo(), line.getItemCode(),
                    resolvePalletFullNo(destPalletNo, line.getItemCode()));
            if (StringUtils.isEmpty(sourceLocCd)) {
                sourceLocCd = move.getSourceLocCd();
            }
            BssInventoryDetailEntity sourceStock = bssInventoryMapper.selectDetailById(inventoryDetailId);
            String destFullNo = resolvePalletFullNo(destPalletNo, line.getItemCode());
            boolean samePallet = sourceStock != null && destPalletNo != null
                    && (destPalletNo.equals(sourceStock.getPalletNo())
                    || destFullNo.equals(sourceStock.getPalletNo()));
            BigDecimal moveQty = line.getMoveQty() == null ? BigDecimal.ZERO : line.getMoveQty();
            if (samePallet) {
                // 同一パレットの場合は倉庫・ロケ番・引当数量を移動前に戻す
                bssInventoryMapper.restoreMatchedInventoryForCancel(inventoryDetailId,
                        move.getSourceWhCd(), sourceLocCd, moveQty,
                        BssInventoryLastStatusEnum.TF_OUTED.getCode(), username, PG_ID_CANCEL);
            } else {
                // 別パレットの場合は移動完了で登録した在庫を削除する
                bssInventoryMapper.deleteReceivedInventoryForCancel(destFullNo, line.getItemCode(),
                        PG_ID_RECEIVE, BssInventoryLastStatusEnum.TF_INED.getCode(),
                        move.getCompletedDate());
                if (sourceStock != null) {
                    // 移動元の在庫が残っている場合は数量・引当数量を戻す
                    bssInventoryMapper.restoreSourceInventoryForCancel(inventoryDetailId, moveQty,
                            BssInventoryLastStatusEnum.TF_OUTED.getCode(), username, PG_ID_CANCEL);
                } else {
                    // 移動元の在庫が削除されている場合は移動前の内容で再登録する
                    BssInventoryDetailEntity restored = new BssInventoryDetailEntity();
                    restored.setId(inventoryDetailId);
                    restored.setPalletNo(resolvePalletFullNo(line.getSourcePalletNo(), line.getItemCode()));
                    restored.setBarcode(resolveDetailBarcode(
                            resolvePalletNo(line.getSourcePalletNo()), line.getItemCode()));
                    restored.setWhCd(move.getSourceWhCd());
                    restored.setLocCd(sourceLocCd);
                    restored.setClassification(line.getClassificationCode());
                    restored.setItemCode(line.getItemCode());
                    restored.setItemName(line.getItemName());
                    restored.setQty(moveQty);
                    restored.setAllocationQty(moveQty);
                    restored.setStatus(BssInventoryStatusEnum.PA.getCode());
                    restored.setLastStatus(BssInventoryLastStatusEnum.TF_OUTED.getCode());
                    restored.setVersion(1);
                    EntityAuditHelper.fillForInsert(restored, now, username, PG_ID_CANCEL);
                    bssInventoryMapper.insertDetail(restored);
                }
            }
        }

        int rows = bssTransferMapper.cancelTransfer(bo.getTransferNo(),
                BssTransferStatusEnum.TF_P.getCode(), BssTransferStatusEnum.TF_F.getCode(),
                username, PG_ID_CANCEL);
        if (rows == 0) {
            throw new ServiceException(MessageUtils.message("E0007"));
        }
        bssTransferMapper.updateTransferDetailStatus(bo.getTransferNo(),
                BssTransferStatusEnum.TF_P.getCode(), username, PG_ID_CANCEL);
        // 移動完了時に登録した在庫履歴を取り除き、移動登録時の状態へ戻す
        bssInventoryMapper.deleteCompletedHistoryByTransferNo(bo.getTransferNo(),
                BssInventoryHistStatusEnum.TF.getCode());
    }

    /**
     * 移動登録を削除し、移動登録前の状態へ戻す（P407）。
     * 在庫の割り当て数量・在庫履歴・移動依頼明細の移動済数量を移動登録前へ戻し、
     * 移動管理と移動登録時に発番したパレットを物理削除する。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteMove(BssMoveDeleteBo bo) {
        if (bo == null || StringUtils.isEmpty(bo.getTransferNo())) {
            throw new ServiceException(MessageUtils.message("E0029",
                    MessageUtils.message("label.transferNo")));
        }

        // 同時操作を防ぐため移動管理を排他ロックする
        BssTransferEntity lockedTransfer = bssTransferMapper
                .selectTransferForUpdate(bo.getTransferNo());
        if (lockedTransfer == null) {
            throw new ServiceException(MessageUtils.message("E0016",
                    MessageUtils.message("label.transfer")));
        }
        if (!BssTransferStatusEnum.TF_P.getCode().equals(lockedTransfer.getStatus())) {
            throw new ServiceException(MessageUtils.message("E0007"));
        }
        BssMoveDetailVo move = selectMoveDetail(bo.getTransferNo());
        if (move == null) {
            throw new ServiceException(MessageUtils.message("E0016",
                    MessageUtils.message("label.transfer")));
        }
        List<BssMoveDetailLineVo> lines = bssTransferMapper.selectMoveDetailLines(bo.getTransferNo());
        if (CollectionUtils.isEmpty(lines)) {
            throw new ServiceException(MessageUtils.message("E0070"));
        }

        String username = SecurityUtils.getLoginUser().getUsername();
        Set<String> requestNos = new HashSet<>();
        Set<String> issuedPalletNos = new HashSet<>();
        for (BssMoveDetailLineVo line : lines) {
            BigDecimal moveQty = line.getMoveQty() == null ? BigDecimal.ZERO : line.getMoveQty();
            String inventoryDetailId = line.getInventoryDetailId();
            if (StringUtils.isNotEmpty(inventoryDetailId)) {
                // 移動登録で増やした引当数量を戻し、最終状況を移動登録前へ戻す
                bssInventoryMapper.revertAllocationForRegistrationDelete(inventoryDetailId,
                        moveQty, BssInventoryLastStatusEnum.PO_INED.getCode(),
                        username, PG_ID_CANCEL);
            }

            // 移動依頼明細の移動済数量を戻す
            String requestNo = StringUtils.trimToNull(line.getTransferRequestNo());
            if (requestNo != null && line.getTransferRequestDetailNo() != null) {
                bssTransferMapper.subtractRequestDetailMovedQty(requestNo,
                        line.getTransferRequestDetailNo(), moveQty,
                        BssTransferStatusEnum.TF.getCode(), username, PG_ID_CANCEL);
                requestNos.add(requestNo);
            }

            // 移動登録時に発番したパレットは物理削除する
            String destPalletNo = line.getDestPalletNo();
            if (StringUtils.isNotEmpty(destPalletNo)
                    && !destPalletNo.equals(line.getSourcePalletNo())) {
                issuedPalletNos.add(destPalletNo);
            }
        }
        for (String requestNo : requestNos) {
            // 未完了の移動依頼は移動依頼へ戻す
            bssTransferMapper.revertRequestStatus(requestNo,
                    BssTransferStatusEnum.TF.getCode(), username, PG_ID_CANCEL);
        }

        // 移動登録で登録した在庫履歴・移動管理を物理削除する
        bssInventoryMapper.deleteHistoryByTransferNo(bo.getTransferNo());
        bssTransferMapper.deleteTransferDetailsPhysically(bo.getTransferNo());
        int rows = bssTransferMapper.deleteTransferPhysically(bo.getTransferNo());
        if (rows == 0) {
            throw new ServiceException(MessageUtils.message("E0007"));
        }

        // 移動登録で発番したパレットを物理削除する
        for (String palletNo : issuedPalletNos) {
            bssGrPalletMapper.deleteDetailsByPalletNo(palletNo);
            bssGrPalletMapper.deletePhysically(palletNo);
        }
    }

    /**
     * 移動先パレットの在庫が移動明細と同じ品目・同じ数量かを判定する
     */
    private boolean isSamePalletInventory(List<BssMoveDetailLineVo> lines,
                                          List<BssInventoryDetailEntity> stock) {
        if (CollectionUtils.isEmpty(stock) || stock.size() != lines.size()) {
            return false;
        }
        Map<String, BigDecimal> moveQtyByItem = new HashMap<>();
        for (BssMoveDetailLineVo line : lines) {
            moveQtyByItem.merge(line.getItemCode(),
                    line.getMoveQty() == null ? BigDecimal.ZERO : line.getMoveQty(), BigDecimal::add);
        }
        Map<String, BigDecimal> stockQtyByItem = new HashMap<>();
        for (BssInventoryDetailEntity row : stock) {
            stockQtyByItem.merge(row.getItemCode(),
                    row.getQty() == null ? BigDecimal.ZERO : row.getQty(), BigDecimal::add);
        }
        if (!moveQtyByItem.keySet().equals(stockQtyByItem.keySet())) {
            return false;
        }
        for (Map.Entry<String, BigDecimal> entry : moveQtyByItem.entrySet()) {
            if (entry.getValue().compareTo(stockQtyByItem.get(entry.getKey())) != 0) {
                return false;
            }
        }
        return true;
    }

    /**
     * 本日の未出庫をロケーション昇順で取得する
     */
    @Override
    public List<BssOutboundLineVo> selectTodayOutboundLines() {
        String today = DateUtils.dateTimeNow("yyyy-MM-dd");
        return bssTransferOrderMapper.selectOutboundLines(today, null, null);
    }

    /**
     * 読み取ったパレットの出庫明細を返す。在庫が無い場合は移動依頼を見ない
     */
    @Override
    public BssOutboundLineVo selectTodayOutboundByPallet(String palletNo) {
        String scanned = StringUtils.trimToEmpty(palletNo);
        if (StringUtils.isEmpty(scanned)) {
            throw new ServiceException(MessageUtils.message("E0003",
                    MessageUtils.message("label.palletNo")));
        }
        // スキャンはバーコードだけで在庫を引き、画面にはその支番の全番号を出す
        List<BssInventoryDetailEntity> stock = bssInventoryMapper.selectPaDetailsByBarcode(
                scanned, BssInventoryStatusEnum.PA.getCode());
        if (CollectionUtils.isEmpty(stock)) {
            throw new ServiceException(MessageUtils.message("E0016",
                    MessageUtils.message("label.inventoryInfo")));
        }
        String fullNo = StringUtils.trimToEmpty(stock.get(0).getPalletNo());
        String header = resolvePalletNo(fullNo);
        String today = DateUtils.dateTimeNow("yyyy-MM-dd");
        List<BssOutboundLineVo> lines = bssTransferOrderMapper.selectOutboundLines(today, null, null);
        BssOutboundLineVo matched = findOutboundLine(lines, scanned, header, fullNo);
        if (matched == null) {
            throw new ServiceException(MessageUtils.message("E0078"));
        }
        matched.setPalletNo(fullNo);
        return matched;
    }

    /**
     * 出庫を確定する。明細は移動完了にし、ヘッダは一部なら移動予定、全部なら移動完了にする
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmOutbound(String requestNo, Integer detailNo, String palletNo) {
        if (StringUtils.isEmpty(requestNo) || detailNo == null) {
            throw new ServiceException(MessageUtils.message("E0029",
                    MessageUtils.message("label.transferRequestNo")));
        }
        if (StringUtils.isEmpty(palletNo)) {
            throw new ServiceException(MessageUtils.message("E0003",
                    MessageUtils.message("label.palletNo")));
        }

        String today = DateUtils.dateTimeNow("yyyy-MM-dd");
        List<BssOutboundLineVo> lines = bssTransferOrderMapper.selectOutboundLines(
                today, requestNo.trim(), detailNo);
        if (CollectionUtils.isEmpty(lines)) {
            throw new ServiceException(MessageUtils.message("E0016",
                    MessageUtils.message("label.transferRequest")));
        }
        BssOutboundLineVo line = lines.get(0);
        // 画面に出ているパレットと違う番号は出庫しない
        String scanned = StringUtils.trimToEmpty(palletNo);
        String stored = StringUtils.trimToEmpty(line.getPalletNo());
        String header = resolvePalletNo(scanned);
        String fullNo = resolveScannedFullNo(scanned);
        // 画面の全番号、読取ったバーコード、パレット番号のいずれでも、同じ支番なら出庫する
        if (!stored.equals(scanned) && !stored.equals(fullNo) && !stored.equals(header)
                && !(StringUtils.isNotEmpty(header) && stored.startsWith(header + "-"))) {
            throw new ServiceException(MessageUtils.message("E0076"));
        }

        BigDecimal usedQty = zeroIfNull(line.getUsedQty());
        BigDecimal lostQty = zeroIfNull(line.getLostQty());
        BigDecimal disposalQty = zeroIfNull(line.getDisposalQty());
        BigDecimal shipQty = usedQty.add(lostQty).add(disposalQty);
        if (shipQty.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ServiceException(MessageUtils.message("E0069",
                    MessageUtils.message("label.storageQty")));
        }

        BssInventoryDetailEntity stock = bssInventoryMapper.selectDetailByPalletAndItem(
                line.getPalletNo(), line.getItemCode());
        if (stock == null || stock.getQty() == null || stock.getQty().compareTo(shipQty) < 0) {
            throw new ServiceException(stock == null
                    ? MessageUtils.message("E0077")
                    : MessageUtils.message("E0071"));
        }

        Date now = new Date();
        String username = SecurityUtils.getLoginUser().getUsername();
        // 出庫した明細は移動完了（TF_F）にする
        int updated = bssTransferOrderMapper.markOutboundDetail(
                requestNo.trim(), detailNo,
                BssTransferStatusEnum.TF_F.getCode(), BssTransferStatusEnum.TF.getCode(),
                username, PG_ID_OUTBOUND);
        if (updated == 0) {
            throw new ServiceException(MessageUtils.message("E0007"));
        }
        // 一部だけ出庫済みならヘッダは移動予定。全部出庫済みなら移動完了にし、完了者と完了日を記録する
        String completedAt = DateUtils.parseDateToStr(DateUtils.YYYY_MM_DD_HH_MM_SS, now);
        int headerRows = bssTransferOrderMapper.refreshOutboundHeaderStatus(
                requestNo.trim(),
                BssTransferStatusEnum.TF_F.getCode(),
                BssTransferStatusEnum.TF_P.getCode(),
                BssTransferStatusEnum.TF.getCode(),
                username, PG_ID_OUTBOUND, completedAt);
        if (headerRows == 0) {
            throw new ServiceException(MessageUtils.message("E0007"));
        }

        bssInventoryMapper.decreaseInventoryForOutbound(
                stock.getId(), shipQty, BssInventoryLastStatusEnum.TF_OUTED.getCode(),
                username, PG_ID_OUTBOUND);
        bssInventoryMapper.deleteInventoryIfEmpty(stock.getId());
        insertOutboundHistory(line, stock, usedQty, lostQty, shipQty, now, username);
    }

    /**
     * 出庫の在庫履歴を登録する
     */
    private void insertOutboundHistory(BssOutboundLineVo line, BssInventoryDetailEntity stock,
                                       BigDecimal usedQty, BigDecimal lostQty, BigDecimal shipQty,
                                       Date now, String username) {
        String zoneCd = StringUtils.trimToNull(bssInventoryMapper.selectZoneCd(stock.getWhCd(), stock.getLocCd()));
        String uom = null;
        if (StringUtils.isNotEmpty(line.getItemCode())) {
            List<MastItemEntity> items = bssInventoryMapper.selectItemsByCodes(List.of(line.getItemCode()));
            if (!CollectionUtils.isEmpty(items) && items.get(0) != null) {
                uom = items.get(0).getPrztic();
            }
        }
        String ioDatetime = DateUtils.parseDateToStr(DateUtils.YYYY_MM_DD_HH_MM_SS, now);
        BssInventoryHistoryEntity history = new BssInventoryHistoryEntity();
        history.setId(IdUtils.nextIdStr());
        history.setWhCd(StringUtils.defaultString(stock.getWhCd()));
        history.setZoneCd(zoneCd == null ? StringUtils.EMPTY : zoneCd);
        history.setLocCd(StringUtils.defaultString(stock.getLocCd()));
        history.setItemCode(line.getItemCode());
        history.setItemName(line.getItemName());
        history.setUom(uom);
        history.setPalletNo(line.getPalletNo());
        history.setBarcode(stockBarcode(line.getPalletNo(), line.getItemCode()));
        history.setStatus(BssInventoryHistStatusEnum.TF_P.getCode());
        // 移動依頼の出庫
        history.setOrderType(BssInvOrderTypeEnum.TR_OUT.getCode());
        history.setStorageQty(shipQty);
        history.setUsedQty(usedQty);
        history.setLostDamagedQty(lostQty);
        history.setTransferRequestNo(line.getRequestNo());
        history.setRequestDatetime(line.getRequestDate());
        history.setRequester(line.getOperatorName());
        history.setIoDatetime(ioDatetime);
        history.setIoOperator(StringUtils.substring(username, 0, 20));
        history.setVersion(1);
        EntityAuditHelper.fillForInsert(history, now, username, PG_ID_OUTBOUND);
        bssInventoryMapper.insertHistory(history);
    }

    /**
     * 使用数・紛失／破損数・破棄数の合計が保管数を超えていないか確認する。
     * 在庫がある明細は、移動元倉庫の在庫だけを許可する。
     */
    private void validateDetailQuantities(String sourceWhCd, List<BssTransferOrderDetailBo> details) {
        if (CollectionUtils.isEmpty(details)) {
            return;
        }
        for (BssTransferOrderDetailBo detail : details) {
            BigDecimal total = zeroIfNull(detail.getUsedQty())
                    .add(zeroIfNull(detail.getLostDamagedQty()))
                    .add(zeroIfNull(detail.getDisposalQty()));
            // 保管数は在庫明細の数量を使う。在庫が無いときだけ画面の保管数を使う
            BigDecimal storageQty = null;
            if (StringUtils.isNotEmpty(detail.getPalletNo()) && StringUtils.isNotEmpty(detail.getItemCode())) {
                BssInventoryDetailEntity stock = bssInventoryMapper.selectDetailByPalletAndItem(
                        detail.getPalletNo(), detail.getItemCode());
                if (stock != null) {
                    // 追加済みの倉庫と違う在庫は、同じ移動依頼に載せない
                    if (StringUtils.isNotEmpty(sourceWhCd) && !sourceWhCd.equals(stock.getWhCd())) {
                        throw new ServiceException(MessageUtils.message("E0083"));
                    }
                    storageQty = stock.getQty();
                }
            }
            if (storageQty == null) {
                storageQty = detail.getStorageQty();
            }
            if (storageQty == null) {
                storageQty = BigDecimal.ZERO;
            }
            if (total.compareTo(storageQty) > 0) {
                throw new ServiceException(MessageUtils.message("E0071"));
            }
        }
    }

    /**
     * null の数量は 0 として扱う
     */
    private BigDecimal zeroIfNull(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    /**
     * 移動依頼番号を採番する（例：O-261123-001）
     */
    private String generateRequestNo() {
        String date = DateUtils.dateTimeNow(DateUtils.YYYYMMDD).substring(2);
        Integer seq = sysRangedSeqService.increaseSequence(
                SEQ_KEY_TRANSFER_REQUEST, date, null, null, null, null);
        return REQUEST_NO_PREFIX + "-" + date + "-"
                + StringUtils.leftPad(String.valueOf(seq), 3, '0');
    }

    /**
     * カンマ区切りのコードを分ける
     */
    private List<String> splitStatusCodes(String codes) {
        if (StringUtils.isEmpty(codes)) {
            return List.of();
        }
        return Arrays.stream(codes.split(","))
                .map(String::trim)
                .filter(StringUtils::isNotEmpty)
                .toList();
    }

    /**
     * 在庫のパレット全番号とバーコードを、移動依頼明細へ写す
     */
    private void fillPalletIdentity(BssTransferOrderDetailBo detail) {
        if (detail == null || StringUtils.isEmpty(detail.getPalletNo()) || StringUtils.isEmpty(detail.getItemCode())) {
            return;
        }
        BssInventoryDetailEntity stock = bssInventoryMapper.selectDetailByPalletAndItem(
                detail.getPalletNo(), detail.getItemCode());
        if (stock == null) {
            return;
        }
        if (StringUtils.isNotEmpty(stock.getPalletNo())) {
            detail.setPalletNo(stock.getPalletNo());
        }
        if (StringUtils.isEmpty(detail.getBarcode())) {
            detail.setBarcode(stock.getBarcode());
        }
    }

    /**
     * 在庫明細のバーコードを履歴へ写す
     */
    private String stockBarcode(String palletNo, String itemCode) {
        BssInventoryDetailEntity stock = bssInventoryMapper.selectDetailByPalletAndItem(palletNo, itemCode);
        return stock == null ? null : stock.getBarcode();
    }

    /**
     * 読み取った値に一致する本日の出庫明細を返す
     */
    private BssOutboundLineVo findOutboundLine(List<BssOutboundLineVo> lines, String scanned,
                                               String header, String fullNo) {
        if (lines == null) {
            return null;
        }
        String scannedItem = scannedItemCode(header, scanned, fullNo);
        BssOutboundLineVo headerMatch = null;
        for (BssOutboundLineVo line : lines) {
            String stored = StringUtils.trimToEmpty(line.getPalletNo());
            if (stored.equals(fullNo) || stored.equals(scanned)) {
                return line;
            }
            boolean samePallet = stored.equals(header)
                    || (StringUtils.isNotEmpty(header) && stored.startsWith(header + "-"));
            if (!samePallet) {
                continue;
            }
            // バーコードや全番号は、同じパレットでも別支番の明細を先に返さない
            if (!header.equals(scanned) && !fullNo.equals(header) && !stored.equals(fullNo) && !stored.equals(header)) {
                continue;
            }
            if (StringUtils.isNotEmpty(scannedItem)
                    && !scannedItem.equals(StringUtils.trimToEmpty(line.getItemCode()))) {
                continue;
            }
            if (headerMatch == null) {
                headerMatch = line;
            }
        }
        return headerMatch;
    }

    /**
     * バーコードまたは全番号から、その支番の品目コードを引く
     */
    private String scannedItemCode(String header, String scanned, String fullNo) {
        if (StringUtils.isEmpty(header) || header.equals(scanned)) {
            return null;
        }
        List<BssGrPalletDetailEntity> details = bssGrPalletMapper.selectDetailsByPalletNos(List.of(header));
        if (details == null) {
            return null;
        }
        for (BssGrPalletDetailEntity detail : details) {
            String detailFullNo = externalWarehouseCommonService.formatPalletFullNo(header, detail.getPalletSubNo());
            if (scanned.equals(StringUtils.trimToEmpty(detail.getBarcode())) || fullNo.equals(detailFullNo)) {
                return StringUtils.trimToEmpty(detail.getItemCode());
            }
        }
        return null;
    }

    /**
     * 出庫画面に出すパレット番号。支番が分かるときは全番号にする
     */
    private String displayPalletFullNo(BssOutboundLineVo line, String header, String fullNo) {
        if (StringUtils.isNotEmpty(fullNo) && !fullNo.equals(header)) {
            return fullNo;
        }
        String stored = StringUtils.trimToEmpty(line.getPalletNo());
        if (stored.startsWith(header + "-")) {
            return stored;
        }
        return resolvePalletFullNo(StringUtils.defaultIfEmpty(header, stored), line.getItemCode());
    }

    /**
     * 読取値をパレット全番号にする。バーコードなら該当支番、全番号ならそのまま
     */
    private String resolveScannedFullNo(String scanned) {
        String trimmed = StringUtils.trimToEmpty(scanned);
        String header = resolvePalletNo(trimmed);
        if (StringUtils.isEmpty(header) || header.equals(trimmed)) {
            return trimmed;
        }
        List<BssGrPalletDetailEntity> details = bssGrPalletMapper.selectDetailsByPalletNos(List.of(header));
        if (details == null) {
            return trimmed;
        }
        for (BssGrPalletDetailEntity detail : details) {
            if (trimmed.equals(StringUtils.trimToEmpty(detail.getBarcode()))) {
                return externalWarehouseCommonService.formatPalletFullNo(header, detail.getPalletSubNo());
            }
            String fullNo = externalWarehouseCommonService.formatPalletFullNo(header, detail.getPalletSubNo());
            if (trimmed.equals(fullNo)) {
                return fullNo;
            }
        }
        return trimmed;
    }

    /**
     * パレット番号、全番号、バーコードからヘッダのパレット番号を引く
     */
    private String resolvePalletNo(String key) {
        String trimmed = StringUtils.trim(key);
        if (StringUtils.isEmpty(trimmed)) {
            return trimmed;
        }
        if (bssGrPalletMapper.countByPalletNo(trimmed) > 0) {
            return trimmed;
        }
        String resolved = bssGrPalletMapper.selectPalletNoByBarcode(trimmed);
        if (StringUtils.isNotEmpty(resolved)) {
            return resolved;
        }
        // 全番号（パレット番号-支番）の末尾を外してヘッダを探す
        String header = trimmed.replaceFirst("-\\d{2}$", "");
        if (!header.equals(trimmed) && bssGrPalletMapper.countByPalletNo(header) > 0) {
            return header;
        }
        return trimmed;
    }

    /**
     * 在庫に残すパレット全番号。支番が取れれば全番号、無ければ読取値
     */
    private String resolvePalletFullNo(String palletNo, String itemCode) {
        String header = resolvePalletNo(palletNo);
        if (StringUtils.isEmpty(header)) {
            return palletNo;
        }
        List<BssGrPalletDetailEntity> details = bssGrPalletMapper.selectDetailsByPalletNos(List.of(header));
        if (details != null) {
            for (BssGrPalletDetailEntity detail : details) {
                if (StringUtils.trimToEmpty(itemCode).equals(StringUtils.trimToEmpty(detail.getItemCode()))) {
                    return externalWarehouseCommonService.formatPalletFullNo(header, detail.getPalletSubNo());
                }
            }
        }
        return StringUtils.defaultIfEmpty(palletNo, header);
    }

    /**
     * 在庫に残すバーコード。支番にあればその13桁、無ければパレット番号
     */
    private String resolveDetailBarcode(String palletNo, String itemCode) {
        String barcode = bssGrPalletMapper.selectBarcodeByPalletAndItem(palletNo, itemCode);
        if (StringUtils.isNotEmpty(barcode)) {
            return StringUtils.substring(barcode, 0, 20);
        }
        return StringUtils.substring(StringUtils.trimToEmpty(palletNo), 0, 20);
    }
}
