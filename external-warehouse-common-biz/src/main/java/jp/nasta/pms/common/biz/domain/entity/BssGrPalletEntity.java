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
     * バーコード
     */
    private String barcode;

    /**
     * 部品区分
     */
    private String classification;

    /**
     * 入庫日
     */
    private String inboundDate;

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
     * 初物フラグ（0:通常 / 1:初物）
     */
    private String firstOfSeasonFlg;

    /**
     * 印刷フラグ（0:未印刷 / 1:印刷済み）
     */
    private String printedFlg;

    /**
     * システム備考
     */
    private String sysMemo;

    /**
     * 備考1
     */
    private String memo1;

    /**
     * 備考2
     */
    private String memo2;

    /**
     * Version
     */
    private Integer version;
}
