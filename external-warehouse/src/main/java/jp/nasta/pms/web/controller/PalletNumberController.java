package jp.nasta.pms.web.controller;

import jp.nasta.pms.common.annotation.Log;
import jp.nasta.pms.common.biz.domain.entity.BssGrPalletDetailEntity;
import jp.nasta.pms.common.biz.domain.entity.BssGrPalletEntity;
import jp.nasta.pms.common.biz.domain.entity.MastLocationEntity;
import jp.nasta.pms.common.core.controller.BaseController;
import jp.nasta.pms.common.core.domain.AjaxResult;
import jp.nasta.pms.common.core.page.TableDataInfo;
import jp.nasta.pms.common.enums.BusinessType;
import jp.nasta.pms.common.utils.MessageUtils;
import jp.nasta.pms.common.utils.StringUtils;
import jp.nasta.pms.externalwarehouse.biz.domain.bo.BssGrPalletBo;
import jp.nasta.pms.externalwarehouse.biz.domain.bo.BssGrPalletSearchBo;
import jp.nasta.pms.externalwarehouse.biz.domain.vo.BssGrPalletVo;
import jp.nasta.pms.externalwarehouse.biz.service.IBssGrPalletService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.util.CollectionUtils;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

/**
 * パレット Controller（bss_gr_pallet）
 *
 * @author nextosd
 */
@RestController
@RequestMapping("/api/pallet")
public class PalletNumberController extends BaseController {

    @Autowired
    private IBssGrPalletService bssGrPalletService;

    /**
     * パレットのリスト
     */
    @GetMapping("/list")
    public TableDataInfo list(BssGrPalletSearchBo searchBo) {
        startPage();
        List<BssGrPalletVo> list = bssGrPalletService.selectList(searchBo);
        return getDataTable(list);
    }

    /**
     * スキャンした入庫ロケが予定倉庫のロケか確認する（SP401）
     */
    @GetMapping("/inbound/location/scan")
    public AjaxResult scanInboundLocation(@RequestParam("whCd") String whCd, @RequestParam("locCd") String locCd) {
        MastLocationEntity location = bssGrPalletService.findInboundLocation(whCd, locCd);
        return success(location);
    }

    /**
     * ロケ入庫を確定する（SP401）。パレット状態を入庫にし、在庫を登録する
     */
    @Log(title = "ロケ入庫登録", businessType = BusinessType.UPDATE)
    @PostMapping("/inbound")
    public AjaxResult inbound(@RequestBody BssGrPalletBo bo) {
        bssGrPalletService.receiveInbound(bo.getPalletNo(), bo.getLocCd(), bo.getPalletSubNo());
        return success(MessageUtils.message("I0001"));
    }

    /**
     * パレット情報の詳細情報
     */
    @GetMapping(value = "/{palletNo}")
    public AjaxResult getInfo(@PathVariable("palletNo") String palletNo) {
        BssGrPalletVo pallet = bssGrPalletService.selectByPalletNo(palletNo);
        if (pallet == null) {
            // E0016=パレット番号は存在しません。
            return error(MessageUtils.message("E0016", MessageUtils.message("label.palletNo")));
        }
        return success(pallet);
    }

    /**
     * パレット番号を発番して登録
     */
    @Log(title = "パレット番号発番", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody BssGrPalletBo bo) {
        AjaxResult validateResult = validatePallet(bo);
        if (validateResult != null) {
            return validateResult;
        }

        int rows = bssGrPalletService.insertPallet(bo);
        if (rows == 0) {
            return error(MessageUtils.message("I0002"));
        }

        // 採番したパレット番号と、最初の支番を呼び出し元へ返す
        AjaxResult ajax = success(MessageUtils.message("I0001"));
        ajax.put("palletNo", bo.getPalletNo());
        if (!CollectionUtils.isEmpty(bo.getDetails())) {
            ajax.put("palletSubNo", bo.getDetails().get(0).getPalletSubNo());
            ajax.put("barcode", bo.getDetails().get(0).getBarcode());
        }
        return ajax;
    }

    /**
     * 同じパレットへ次の支番を追加する。パレット番号は採番しない
     */
    @Log(title = "パレット支番追加", businessType = BusinessType.INSERT)
    @PostMapping("/{palletNo}/detail")
    public AjaxResult appendDetail(@PathVariable("palletNo") String palletNo,
                                   @RequestBody BssGrPalletBo bo) {
        String subNo = bssGrPalletService.appendDetail(palletNo, bo);
        AjaxResult ajax = success(MessageUtils.message("I0001"));
        ajax.put("palletNo", palletNo);
        ajax.put("palletSubNo", subNo);
        if (bo != null && !CollectionUtils.isEmpty(bo.getDetails())) {
            ajax.put("barcode", bo.getDetails().get(0).getBarcode());
        }
        return ajax;
    }

    /**
     * パレット情報を更新
     */
    @Log(title = "パレット情報更新", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody BssGrPalletBo bo) {
        if (StringUtils.isEmpty(bo.getPalletNo()) || bo.getVersion() == null) {
            // 該当データは既に別のユーザーより更新されました。
            return error(MessageUtils.message("E0007"));
        }

        AjaxResult validateResult = validatePallet(bo);
        if (validateResult != null) {
            return validateResult;
        }

        int rows = bssGrPalletService.updatePallet(bo);
        if (rows == 0) {
            // 該当データは既に別のユーザーより更新されました。
            return error(MessageUtils.message("E0007"));
        }
        return success(MessageUtils.message("I0001"));
    }

    /**
     * パレット番号表を印刷済みにする。
     * 印刷済みの場合は現状のままとする。
     */
    @Log(title = "パレット番号表印刷", businessType = BusinessType.UPDATE)
    @PutMapping("/{palletNo}/printed")
    public AjaxResult markPrinted(@PathVariable("palletNo") String palletNo,
                                  @RequestParam("palletSubNo") String palletSubNo) {
        if (StringUtils.isEmpty(palletNo)) {
            return error(MessageUtils.message("E0003", MessageUtils.message("label.palletNo")));
        }
        if (StringUtils.isEmpty(palletSubNo)) {
            return error(MessageUtils.message("E0003", MessageUtils.message("label.palletNo")));
        }

        int rows = bssGrPalletService.updatePrintedFlg(palletNo, palletSubNo);
        if (rows == 0) {
            // パレット番号は存在しません。
            return error(MessageUtils.message("E0016", MessageUtils.message("label.palletNo")));
        }
        return success(MessageUtils.message("I0001"));
    }

    /**
     * パレット情報を物理削除
     */
    @Log(title = "パレット情報削除", businessType = BusinessType.DELETE)
    @DeleteMapping("/{palletNo}")
    public AjaxResult remove(@PathVariable("palletNo") String palletNo) {
        if (StringUtils.isEmpty(palletNo)) {
            return error(MessageUtils.message("E0003", MessageUtils.message("label.palletNo")));
        }

        BssGrPalletEntity entity = new BssGrPalletEntity();
        entity.setPalletNo(palletNo);

        int rows = bssGrPalletService.deletePallet(entity);
        if (rows == 0) {
            // パレット番号は存在しません。
            return error(MessageUtils.message("E0016", MessageUtils.message("label.palletNo")));
        }
        return success(MessageUtils.message("I0001"));
    }

    /**
     * 入力チェックを行う
     *
     * @param bo パレット
     * @return エラーがない場合は null
     */
    private AjaxResult validatePallet(BssGrPalletBo bo) {
        if (StringUtils.isEmpty(bo.getClassification())) {
            // 区分は必須選択項目です。
            return error(MessageUtils.message("E0023", MessageUtils.message("label.classification")));
        }
        if (StringUtils.isEmpty(bo.getWhCd())) {
            return error(MessageUtils.message("E0003", MessageUtils.message("label.warehouse")));
        }
        if (CollectionUtils.isEmpty(bo.getDetails())) {
            return error(MessageUtils.message("E0003", MessageUtils.message("label.loadedItem")));
        }

        for (BssGrPalletDetailEntity detail : bo.getDetails()) {
            if (StringUtils.isEmpty(detail.getItemCode())) {
                return error(MessageUtils.message("E0003", MessageUtils.message("label.partItemCode")));
            }
            if (detail.getStorageQty() == null) {
                return error(MessageUtils.message("E0003", MessageUtils.message("label.storageQty")));
            }
            // 保管数は 0 より大きい値のみ登録できる
            if (detail.getStorageQty().compareTo(BigDecimal.ZERO) <= 0) {
                return error(MessageUtils.message("E0069", MessageUtils.message("label.storageQty")));
            }
        }

        // 前後の空白を除去して保存する
        bo.setClassification(bo.getClassification().trim());
        bo.setWhCd(bo.getWhCd().trim());
        // 画面にロケ番が無い場合は空のまま保存する。倉庫の先頭ロケ番などは補わない
        bo.setLocCd(StringUtils.isEmpty(bo.getLocCd()) ? StringUtils.EMPTY : bo.getLocCd().trim());
        if (bo.getAssigneeBy() != null) {
            bo.setAssigneeBy(bo.getAssigneeBy().trim());
        }
        for (BssGrPalletDetailEntity detail : bo.getDetails()) {
            detail.setItemCode(detail.getItemCode().trim());
            if (detail.getPalletStatus() != null) {
                detail.setPalletStatus(detail.getPalletStatus().trim());
            }
            if (detail.getSysMemo() != null) {
                detail.setSysMemo(detail.getSysMemo().trim());
            }
            if (detail.getMemo1() != null) {
                detail.setMemo1(detail.getMemo1().trim());
            }
            if (detail.getMemo2() != null) {
                detail.setMemo2(detail.getMemo2().trim());
            }
            if (detail.getFirstOfSeasonFlg() != null) {
                detail.setFirstOfSeasonFlg(detail.getFirstOfSeasonFlg().trim());
            }
        }
        return null;
    }
}
