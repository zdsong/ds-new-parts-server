package jp.nasta.pms.externalwarehouse.biz.domain.bo;

import jp.nasta.pms.common.biz.domain.entity.BssGrPalletDetailEntity;
import jp.nasta.pms.common.biz.domain.entity.BssGrPalletEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serial;
import java.util.List;

/**
 * パレット 登録・更新パラメータ (bss_gr_pallet)
 *
 * パレット情報（ヘッダ）と積載明細（明細）をまとめて受け取る。
 *
 * @author nextosd
 */
@EqualsAndHashCode(callSuper = true)
@Data
public class BssGrPalletBo extends BssGrPalletEntity {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 積載明細
     */
    private List<BssGrPalletDetailEntity> details;

    /**
     * 入庫する支番。ロケ入庫は、この支番だけを入庫する
     */
    private String palletSubNo;

    /**
     * 入庫時に読み取ったロケ番。支番の明細へ保存する
     */
    private String locCd;
}
