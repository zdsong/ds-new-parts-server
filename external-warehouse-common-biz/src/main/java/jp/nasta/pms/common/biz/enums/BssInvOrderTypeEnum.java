package jp.nasta.pms.common.biz.enums;

/**
 * 在庫履歴の注文タイプ（辞書：bss_inv_order_type）
 * GR_PET:パレット TR_OUT:移動依頼出庫 SK_MOVE:庫内移動
 */
public enum BssInvOrderTypeEnum {

    /**
     * パレット（入庫）
     */
    GR_PET("GR_PET", "パレット"),

    /**
     * 移動依頼出庫
     */
    TR_OUT("TR_OUT", "移動依頼出庫"),

    /**
     * 庫内移動
     */
    SK_MOVE("SK_MOVE", "庫内移動");

    /**
     * 辞書タイプ
     */
    public static final String DICT_TYPE = "bss_inv_order_type";

    private final String code;
    private final String info;

    BssInvOrderTypeEnum(String code, String info) {
        this.code = code;
        this.info = info;
    }

    public String getCode() {
        return code;
    }

    public String getInfo() {
        return info;
    }
}
