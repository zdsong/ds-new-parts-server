package jp.nasta.pms.externalwarehouse.biz.domain.bo;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 在庫入庫明細
 *
 * パレット積載明細を、在庫情報詳細と在庫履歴の両方へ登録するときの共通内容。
 *
 * @author nextosd
 */
@Data
public class BssInventoryInboundLineBo {

    /**
     * 品目コード
     */
    private String itemCode;

    /**
     * 品目名
     */
    private String itemName;

    /**
     * 単位
     */
    private String uom;

    /**
     * 数量
     */
    private BigDecimal qty;

    /**
     * 保管区分
     */
    private String storageType;

    /**
     * 備考
     */
    private String remarks;

    /**
     * 支番の13桁バーコード
     */
    private String barcode;

    /**
     * 支番
     */
    private String palletSubNo;

    /**
     * 支番の入庫日
     */
    private String inboundDate;

    /**
     * 支番の保管エリア
     */
    private String zoneCd;

    /**
     * 支番のロケ番
     */
    private String locCd;
}
