package jp.nasta.pms.externalwarehouse.biz.domain.bo;

import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * パレット 検索パラメータ (bss_gr_pallet)
 *
 * @author nextosd
 */
@Data
public class BssGrPalletSearchBo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * パレット番号
     */
    private String palletNo;

    /**
     * 倉庫コード
     */
    private String whCd;

    /**
     * ロケーションコード（ロケ番）
     */
    private String locCd;

    /**
     * 品目コード
     */
    private String itemCode;

    /**
     * 品目名
     */
    private String itemName;

    /**
     * 区分
     */
    private String classification;

    /**
     * 入庫日（yyyy-MM-dd または yyyy/MM/dd）
     */
    private String inboundDate;

    /**
     * 初物フラグ（0:通常 / 1:初物）
     */
    private String firstOfSeasonFlg;

    /**
     * パレット状態（カンマ区切り。複数指定可）
     */
    private String palletStatus;

    /**
     * パレット状態（検索用に分解したコード）
     */
    private List<String> palletStatuses;
}
