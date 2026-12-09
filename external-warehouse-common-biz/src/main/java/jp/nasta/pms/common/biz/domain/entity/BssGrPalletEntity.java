package jp.nasta.pms.common.biz.domain.entity;

import jp.nasta.pms.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serial;

/**
 * パレット (bss_gr_pallet)
 *
 * @author nextosd
 */
@EqualsAndHashCode(callSuper = true)
@Data
public class BssGrPalletEntity extends BaseEntity {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * パレット番号情報ID
     */
    private String id;

    /**
     * パレット番号
     */
    private String palletNo;

    /**
     * 部品区分
     */
    private String classification;

    /**
     * 保管場所
     */
    private String whCd;

    /**
     * 保管エリアコード
     */
    private String zoneCd;

    /**
     * ロケコード
     */
    private String locCd;

    /**
     * 担当者
     */
    private String assigneeBy;

    /**
     * Version
     */
    private Integer version;
}
