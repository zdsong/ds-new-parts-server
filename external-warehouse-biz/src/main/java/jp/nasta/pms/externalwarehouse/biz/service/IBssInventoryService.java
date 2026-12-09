package jp.nasta.pms.externalwarehouse.biz.service;

import jp.nasta.pms.common.biz.domain.entity.BssInventoryDetailEntity;
import jp.nasta.pms.common.biz.domain.entity.MastLocationEntity;
import jp.nasta.pms.externalwarehouse.biz.domain.bo.BssInventorySearchBo;
import jp.nasta.pms.externalwarehouse.biz.domain.vo.BssInventoryItemVo;
import jp.nasta.pms.externalwarehouse.biz.domain.vo.BssInventoryListVo;
import jp.nasta.pms.externalwarehouse.biz.domain.vo.BssInventoryLocationVo;
import jp.nasta.pms.externalwarehouse.biz.domain.vo.BssGrPalletVo;

import java.util.List;

/**
 * 在庫情報 Serviceインタフェース
 *
 * @author nextosd
 */
public interface IBssInventoryService {

    /**
     * パレット番号表の初回印刷に合わせて、在庫情報詳細と在庫履歴を登録する
     *
     * @param pallet パレット情報（積載明細を含む）
     */
    void registerInboundFromPallet(BssGrPalletVo pallet);

    /**
     * パレットの入庫に合わせて、在庫情報詳細と在庫履歴を登録する
     *
     * @param pallet パレット情報（積載明細と入庫ロケを含む）
     * @param pgId   登録プログラムＩＤ
     */
    void registerInboundFromPallet(BssGrPalletVo pallet, String pgId);

    /**
     * 在庫一覧を取得する
     *
     * @param searchBo 検索条件
     * @return 在庫一覧
     */
    List<BssInventoryListVo> selectStockList(BssInventorySearchBo searchBo);

    /**
     * 品目の在庫詳細を取得する
     *
     * @param itemCode 品目コード
     * @return 在庫詳細。無い場合は null
     */
    BssInventoryItemVo selectItemDetail(String itemCode);

    /**
     * ロケ番の在庫詳細を取得する
     *
     * @param whCd  倉庫コード
     * @param locCd ロケコード
     * @return 在庫詳細。無い場合は null
     */
    BssInventoryLocationVo selectLocationDetail(String whCd, String locCd);

    /**
     * 在庫中のパレット明細を取得する（SP701）
     *
     * @param palletNo パレット番号
     * @return 在庫明細
     */
    BssInventoryDetailEntity selectStockByPallet(String palletNo);

    /**
     * 読み取ったロケ番が、パレットの倉庫に属し、在庫ロケと違うか確認する（SP701）
     *
     * @param palletNo パレット番号
     * @param locCd    読み取ったロケ番
     * @return 移動先ロケーション
     */
    MastLocationEntity selectStockByPalletLocation(String palletNo, String locCd);

    /**
     * 倉庫内移動を確定する（SP701）
     *
     * @param palletNo パレット番号
     * @param locCd    移動先ロケコード
     */
    void confirmInternalMove(String palletNo, String locCd);
}
