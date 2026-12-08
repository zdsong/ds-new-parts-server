package jp.nasta.pms.common.biz.domain.entity;

import jp.nasta.pms.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serial;
import java.math.BigDecimal;

/**
 * パレット明細 (bss_gr_pallet_detail)
 *
 * @author nextosd
 */
@EqualsAndHashCode(callSuper = true)
@Data
public class BssGrPalletDetailEntity extends BaseEntity {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * パレット番号詳細情報ID
     */
    private String id;

    /**
     * パレット番号
     */
    private String palletNo;

    /**
     * 支番
     */
    private String palletSubNo;

    /**
     * 品目コード
     */
    private String itemCode;

    /**
     * 品目名
     */
    private String itemName;

    /**
     * 保管数
     */
    private BigDecimal storageQty;

    /**
     * 保管容量
     */
    private BigDecimal storageCapacity;

    /**
     * パレット状態（create:作成 / pa:入庫 / cancel:キャンセル）
     */
    private String palletStatus;

    /**
     * 使用可否（0:使用可 / 1:使用不可）
     */
    private String usableFlag;

    /**
     * 備考
     */
    private String remarks;

    /**
     * Version
     */
    private Integer version;
}
