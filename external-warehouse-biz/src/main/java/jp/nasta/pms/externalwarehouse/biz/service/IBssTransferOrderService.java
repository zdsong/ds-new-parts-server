package jp.nasta.pms.externalwarehouse.biz.service;

import jp.nasta.pms.externalwarehouse.biz.domain.bo.BssMoveCancelBo;
import jp.nasta.pms.externalwarehouse.biz.domain.bo.BssMoveCompleteBo;
import jp.nasta.pms.externalwarehouse.biz.domain.bo.BssMoveDeleteBo;
import jp.nasta.pms.externalwarehouse.biz.domain.bo.BssTransferCandidateSearchBo;
import jp.nasta.pms.externalwarehouse.biz.domain.bo.BssTransferOrderBo;
import jp.nasta.pms.externalwarehouse.biz.domain.bo.BssTransferSearchBo;
import jp.nasta.pms.externalwarehouse.biz.domain.vo.BssOutboundLineVo;
import jp.nasta.pms.externalwarehouse.biz.domain.vo.BssMoveDetailVo;
import jp.nasta.pms.externalwarehouse.biz.domain.vo.BssTransferCandidateVo;
import jp.nasta.pms.externalwarehouse.biz.domain.vo.BssTransferDetailVo;
import jp.nasta.pms.externalwarehouse.biz.domain.vo.BssTransferListVo;

import java.util.List;

/**
 * 移動依頼 Serviceインタフェース
 */
public interface IBssTransferOrderService {

    /**
     * 移動依頼一覧を取得する
     *
     * @param searchBo 検索条件
     * @return 移動依頼一覧
     */
    List<BssTransferListVo> selectTransferList(BssTransferSearchBo searchBo);

    /**
     * 移動依頼（出庫）の対象となる在庫明細を取得する
     *
     * @param searchBo 検索条件
     * @return 在庫明細
     */
    List<BssTransferCandidateVo> selectTransferCandidates(BssTransferCandidateSearchBo searchBo);

    /**
     * 移動依頼を登録する
     *
     * @param bo 移動依頼
     * @return 移動依頼番号
     */
    String insertTransferOrder(BssTransferOrderBo bo);

    /**
     * 移動依頼詳細を取得する
     *
     * @param requestNo 移動依頼番号
     * @return 移動依頼詳細。無い場合は null
     */
    BssTransferDetailVo selectTransferDetail(String requestNo);

    /**
     * 移動依頼を更新する（ヘッダ・明細の移動数）
     *
     * @param bo 移動依頼
     */
    void updateTransferOrder(BssTransferOrderBo bo);

    /**
     * 移動依頼を削除する。移動依頼（TF）のときだけ、ヘッダと明細を物理削除する
     *
     * @param requestNo 移動依頼番号
     */
    void deleteTransferOrder(String requestNo);

    /**
     * 移動情報詳細を取得する
     *
     * @param transferNo 移動番号
     * @return 移動情報詳細。無い場合は null
     */
    BssMoveDetailVo selectMoveDetail(String transferNo);

    /**
     * パレット番号から移動登録済みの移動情報を取得する
     *
     * @param palletNo パレット番号
     * @return 移動情報。対象が無い場合は null
     */
    BssMoveDetailVo selectReceiveMove(String palletNo);

    /**
     * 移動完了を行う
     *
     * @param bo 移動完了の内容
     */
    void completeMove(BssMoveCompleteBo bo);

    /**
     * 移動完了取消を行う
     *
     * @param bo 移動完了取消の内容
     */
    void cancelMove(BssMoveCancelBo bo);

    /**
     * 移動登録を削除し、移動登録前の状態へ戻す
     *
     * @param bo 移動登録削除の内容
     */
    void deleteMove(BssMoveDeleteBo bo);

    /**
     * 本日の未出庫をロケーション昇順で取得する（SP501）
     *
     * @return 出庫明細
     */
    List<BssOutboundLineVo> selectTodayOutboundLines();

    /**
     * パレット番号で本日の出庫明細を取得する。
     * 先に在庫の有無を確認し、在庫があるときだけ移動依頼を確認する。
     *
     * @param palletNo パレット番号
     * @return 出庫明細
     */
    BssOutboundLineVo selectTodayOutboundByPallet(String palletNo);

    /**
     * 出庫を確定する。移動依頼明細を移動予定にし、在庫を減らして履歴を残す
     *
     * @param requestNo 移動依頼番号
     * @param detailNo 明細番号
     * @param palletNo 読み取ったパレット番号
     */
    void confirmOutbound(String requestNo, Integer detailNo, String palletNo);
}
