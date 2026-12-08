package jp.nasta.pms.externalwarehouse.biz.domain.vo;

import lombok.Data;

import java.math.BigDecimal;

/**
 * ロケ出庫登録（SP501）の 1 件
 */
@Data
public class BssOutboundLineVo {

    /**
     * 移動依頼番号
     */
    private String requestNo;

    /**
     * 明細番号
     */
    private Integer detailNo;

    /**
     * ロケーション
     */
    private String location;

    /**
     * パレット番号
     */
    private String palletNo;

    /**
     * 品目コード
     */
    private String itemCode;

    /**
     * 品目名
     */
    private String itemName;

    /**
     * 品目区分の表示名
     */
    private String categoryLabel;

    /**
     * 出庫数量（使用数）
     */
    private BigDecimal quantity;

    /**
     * 使用数
     */
    private BigDecimal usedQty;

    /**
     * 紛失／破損数
     */
    private BigDecimal lostQty;

    /**
     * 破棄数
     */
    private BigDecimal disposalQty;

    /**
     * 担当者
     */
    private String operatorName;

    /**
     * 初物フラグ（1:初物）
     */
    private String firstOfSeasonFlg;

    /**
     * システム備考
     */
    private String systemRemark;

    /**
     * 移動先倉庫
     */
    private String warehouseName;

    /**
     * 備考1
     */
    private String memo1;

    /**
     * 備考2
     */
    private String memo2;

    /**
     * 移動元倉庫コード（在庫の倉庫）
     */
    private String sourceWhCd;

    /**
     * 移動依頼日
     */
    private String requestDate;
}
