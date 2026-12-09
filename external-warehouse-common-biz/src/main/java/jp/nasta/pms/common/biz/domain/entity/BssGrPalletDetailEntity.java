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
     * 保管エリア。支番ごとに持つ
     */
    private String zoneCd;

    /**
     * ロケ番。支番ごとに持つ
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
     * 印刷フラグ（0:未印刷 / 1:印刷済み）。印刷済みの支番は変更しない
     */
    private String printedFlg;

    /**
     * 初物フラグ（0:通常 / 1:初物）。支番ごとに持つ
     */
    private String firstOfSeasonFlg;

    /**
     * システム備考。支番ごとに持つ
     */
    private String sysMemo;

    /**
     * 備考1。支番ごとに持つ
     */
    private String memo1;

    /**
     * 備考2。支番ごとに持つ
     */
    private String memo2;

    /**
     * 入庫日。支番ごとに持つ
     */
    private String inboundDate;

    /**
     * バーコード（13桁の数字）。支番ごとに一意
     */
    private String barcode;

    /**
     * Version
     */
    private Integer version;
}
