package jp.nasta.pms.web.controller;

import jp.nasta.pms.common.core.controller.BaseController;
import jp.nasta.pms.common.core.domain.AjaxResult;
import jp.nasta.pms.common.utils.MessageUtils;
import jp.nasta.pms.externalwarehouse.biz.domain.bo.BssMoveCancelBo;
import jp.nasta.pms.externalwarehouse.biz.domain.bo.BssMoveCompleteBo;
import jp.nasta.pms.externalwarehouse.biz.domain.bo.BssMoveDeleteBo;
import jp.nasta.pms.externalwarehouse.biz.domain.bo.BssTransferCandidateSearchBo;
import jp.nasta.pms.externalwarehouse.biz.domain.bo.BssTransferOrderBo;
import jp.nasta.pms.externalwarehouse.biz.domain.bo.BssTransferOrderDetailBo;
import jp.nasta.pms.externalwarehouse.biz.domain.bo.BssTransferSearchBo;
import jp.nasta.pms.externalwarehouse.biz.service.IBssTransferOrderService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 移動依頼 Controller
 */
@RestController
@RequestMapping("/api/transfer")
public class TransferOrderController extends BaseController {

    @Autowired
    private IBssTransferOrderService bssTransferOrderService;

    /**
     * 移動依頼一覧を取得する
     *
     * @param searchBo 検索条件
     * @return 移動依頼一覧
     */
    @GetMapping("/list")
    public AjaxResult list(BssTransferSearchBo searchBo) {
        return success(bssTransferOrderService.selectTransferList(searchBo));
    }

    /**
     * 移動依頼（出庫）の対象となる在庫明細を取得する
     *
     * @param searchBo 検索条件
     * @return 在庫明細
     */
    @GetMapping("/candidates")
    public AjaxResult candidates(BssTransferCandidateSearchBo searchBo) {
        return success(bssTransferOrderService.selectTransferCandidates(searchBo));
    }

    /**
     * 移動依頼を登録する
     *
     * @param bo 移動依頼
     * @return 移動依頼番号
     */
    @PostMapping("/request")
    public AjaxResult request(@RequestBody BssTransferOrderBo bo) {
        return success(bssTransferOrderService.insertTransferOrder(bo));
    }

    /**
     * 本日の未出庫をロケーション昇順で取得する（SP501）
     *
     * @return 出庫明細
     */
    @GetMapping("/outbound/today")
    public AjaxResult outboundToday() {
        return success(bssTransferOrderService.selectTodayOutboundLines());
    }

    /**
     * スキャンしたパレットの本日の出庫明細を取得する（SP501）。
     * 在庫を確認してから、移動依頼の有無を確認する。
     *
     * @param palletNo パレット番号
     * @return 出庫明細
     */
    @GetMapping("/outbound/pallet/scan")
    public AjaxResult scanOutboundPallet(@RequestParam("palletNo") String palletNo) {
        return success(bssTransferOrderService.selectTodayOutboundByPallet(palletNo));
    }

    /**
     * 出庫を確定する（SP501）。移動依頼を更新し、在庫を減らす
     *
     * @param bo 移動依頼番号・明細番号・パレット番号
     * @return 処理結果
     */
    @PostMapping("/outbound")
    public AjaxResult outbound(@RequestBody BssTransferOrderDetailBo bo) {
        bssTransferOrderService.confirmOutbound(bo.getTransferRequestNo(), bo.getDetailNo(), bo.getPalletNo());
        return success(MessageUtils.message("I0001"));
    }

    /**
     * 移動依頼詳細を取得する
     *
     * @param requestNo 移動依頼番号
     * @return 移動依頼詳細
     */
    @GetMapping("/detail")
    public AjaxResult detail(@RequestParam("requestNo") String requestNo) {
        return success(bssTransferOrderService.selectTransferDetail(requestNo));
    }

    /**
     * 移動依頼を更新する
     *
     * @param bo 移動依頼
     * @return 更新結果
     */
    @PostMapping("/update")
    public AjaxResult update(@RequestBody BssTransferOrderBo bo) {
        bssTransferOrderService.updateTransferOrder(bo);
        return success();
    }

    /**
     * 移動依頼を削除する。移動依頼（TF）のときだけ削除できる
     *
     * @param bo 移動依頼番号
     * @return 削除結果
     */
    @PostMapping("/request/delete")
    public AjaxResult deleteRequest(@RequestBody BssTransferOrderBo bo) {
        bssTransferOrderService.deleteTransferOrder(bo.getRequestNo());
        return success();
    }

    /**
     * 移動情報詳細を取得する
     *
     * @param transferNo 移動番号
     * @return 移動情報詳細
     */
    @GetMapping("/move/detail")
    public AjaxResult moveDetail(@RequestParam("transferNo") String transferNo) {
        return success(bssTransferOrderService.selectMoveDetail(transferNo));
    }

    /**
     * 移動先パレットの移動情報を取得する（SP401 読取）
     *
     * @param palletNo パレット番号
     * @return 移動情報
     */
    @GetMapping("/receive/scan")
    public AjaxResult receiveScan(@RequestParam("palletNo") String palletNo) {
        return success(bssTransferOrderService.selectReceiveMove(palletNo));
    }

    /**
     * 移動完了を登録する（SP401）
     *
     * @param bo 移動完了の内容
     * @return 処理結果
     */
    @PostMapping("/complete")
    public AjaxResult complete(@RequestBody BssMoveCompleteBo bo) {
        bssTransferOrderService.completeMove(bo);
        return success();
    }

    /**
     * 移動完了取消を行う
     *
     * @param bo 移動完了取消の内容
     * @return 処理結果
     */
    @PostMapping("/cancel")
    public AjaxResult cancel(@RequestBody BssMoveCancelBo bo) {
        bssTransferOrderService.cancelMove(bo);
        return success();
    }

    /**
     * 移動登録を削除し、移動登録前の状態へ戻す
     *
     * @param bo 移動登録削除の内容
     * @return 処理結果
     */
    @PostMapping("/delete")
    public AjaxResult delete(@RequestBody BssMoveDeleteBo bo) {
        bssTransferOrderService.deleteMove(bo);
        return success();
    }
}
