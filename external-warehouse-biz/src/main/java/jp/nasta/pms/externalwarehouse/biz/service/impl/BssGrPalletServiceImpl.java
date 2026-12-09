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
     * バーコードの最大桁数
     */
    private static final int BARCODE_MAX = 20;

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
        BssGrPalletVo pallet = bssGrPalletMapper.selectByPalletNo(palletNo);
        if (pallet == null) {
            return null;
        }
        List<String> palletNos = new ArrayList<>();
        palletNos.add(palletNo);
        pallet.setDetails(bssGrPalletMapper.selectDetailsByPalletNos(palletNos));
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

        // バーコードはパレット番号と同じ値を登録する（桁数は表の定義に合わせる）
        bo.setBarcode(StringUtils.substring(bo.getPalletNo(), 0, BARCODE_MAX));
        bo.setId(IdUtils.nextIdStr());
        // 発番直後は未印刷とする（呼び出し元が指定した場合はその値を優先する）
        if (StringUtils.isEmpty(bo.getPrintedFlg())) {
            bo.setPrintedFlg(BssPrintedFlgEnum.UNPRINTED.getCode());
        }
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
        // 印刷済みのパレットは変更できない（番号表を貼り付けた後の改変を防ぐ）
        BssGrPalletVo current = bssGrPalletMapper.selectByPalletNo(bo.getPalletNo());
        if (current == null) {
            // パレット番号は存在しません。
            throw new ServiceException(MessageUtils.message("E0016", MessageUtils.message("label.palletNo")));
        }
        if (BssPrintedFlgEnum.PRINTED.getCode().equals(current.getPrintedFlg())) {
            // パレット番号表を印刷済みのため、更新できません。
            throw new ServiceException(MessageUtils.message("E0068"));
        }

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

        // 画面から外した明細を残さないため、旧明細は削除してから登録し直す
        bssGrPalletMapper.deleteDetailsByPalletNo(bo.getPalletNo());
        insertDetails(bo.getPalletNo(), bo.getDetails(), now, username, PG_ID_UPDATE);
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
        // 明細を先に消してからヘッダを消す
        bssGrPalletMapper.deleteDetailsByPalletNo(entity.getPalletNo());
        return bssGrPalletMapper.deletePhysically(entity.getPalletNo());
    }

    /**
     * パレット番号表を印刷済みにする。
     * 印刷済みの場合は現状のままとする。
     *
     * @param palletNo パレット番号
     * @return 更新件数。存在しない場合は 0
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public int updatePrintedFlg(String palletNo) {
        BssGrPalletVo current = selectByPalletNo(palletNo);
        if (current == null) {
            return 0;
        }
        if (BssPrintedFlgEnum.PRINTED.getCode().equals(current.getPrintedFlg())) {
            return 1;
        }

        BssGrPalletEntity entity = new BssGrPalletEntity();
        entity.setPalletNo(palletNo);
        entity.setPrintedFlg(BssPrintedFlgEnum.PRINTED.getCode());
        entity.setUpdateTime(new Date());
        entity.setUpdateBy(SecurityUtils.getLoginUser().getUsername());
        entity.setUpdatePgId(PG_ID_UPDATE);
        int rows = bssGrPalletMapper.updatePrintedFlg(entity);
        if (rows == 0) {
            return 1;
        }
        return rows;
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
     * @param palletNo パレット番号
     * @param locCd    入庫ロケ
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void receiveInbound(String palletNo, String locCd) {
        if (StringUtils.isEmpty(palletNo)) {
            throw new ServiceException(MessageUtils.message("E0003", MessageUtils.message("label.palletNo")));
        }
        BssGrPalletVo pallet = selectByPalletNo(palletNo.trim());
        if (pallet == null) {
            throw new ServiceException(MessageUtils.message("E0016", MessageUtils.message("label.palletNo")));
        }
        if (CollectionUtils.isEmpty(pallet.getDetails())) {
            throw new ServiceException(MessageUtils.message("E0003", MessageUtils.message("label.loadedItem")));
        }
        // 作成以外のパレットは入庫しない。メッセージには現在の状態名を入れる
        boolean creatable = pallet.getDetails().stream()
                .allMatch(detail -> PALLET_STATUS_CREATE.equals(detail.getPalletStatus()));
        if (!creatable) {
            throw new ServiceException(MessageUtils.message("E0074", palletStatusLabel(pallet.getDetails())));
        }

        MastLocationEntity location = findInboundLocation(pallet.getWhCd(), locCd);
        Date now = new Date();
        String username = SecurityUtils.getLoginUser().getUsername();
        int rows = bssGrPalletMapper.updateDetailStatus(
                pallet.getPalletNo(), PALLET_STATUS_PA, PALLET_STATUS_CREATE,
                now, username, PG_ID_INBOUND);
        if (rows == 0) {
            BssGrPalletVo latest = selectByPalletNo(pallet.getPalletNo());
            String label = latest == null ? StringUtils.EMPTY : palletStatusLabel(latest.getDetails());
            throw new ServiceException(MessageUtils.message("E0074", label));
        }

        // 入庫したロケと入庫日をパレットへ残す
        String zoneCd = location.getZoneCd() == null ? StringUtils.EMPTY : location.getZoneCd();
        BssGrPalletEntity header = new BssGrPalletEntity();
        header.setPalletNo(pallet.getPalletNo());
        header.setLocCd(location.getLocCd());
        header.setZoneCd(zoneCd);
        header.setInboundDate(DateUtils.parseDateToStr(DateUtils.YYYY_MM_DD_HH_MM_SS, now));
        header.setUpdateTime(now);
        header.setUpdateBy(username);
        header.setUpdatePgId(PG_ID_INBOUND);
        bssGrPalletMapper.updateInboundPlace(header);

        pallet.setLocCd(location.getLocCd());
        pallet.setZoneCd(zoneCd);
        pallet.setInboundDate(header.getInboundDate());
        for (BssGrPalletDetailEntity detail : pallet.getDetails()) {
            detail.setPalletStatus(PALLET_STATUS_PA);
        }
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
     * 積載明細を登録する。支番は並び順で 001 から振り直す。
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
            // 支番は 3 桁（001〜）
            detail.setPalletSubNo(String.format("%03d", seq));
            seq++;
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
        if (StringUtils.isEmpty(entity.getFirstOfSeasonFlg())) {
            entity.setFirstOfSeasonFlg(FIRST_OF_SEASON_OFF);
        }
        if (entity.getAssigneeBy() != null) {
            entity.setAssigneeBy(StringUtils.substring(entity.getAssigneeBy().trim(), 0, ASSIGNEE_MAX));
        }
        if (entity.getBarcode() != null) {
            entity.setBarcode(StringUtils.substring(entity.getBarcode(), 0, BARCODE_MAX));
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
}
