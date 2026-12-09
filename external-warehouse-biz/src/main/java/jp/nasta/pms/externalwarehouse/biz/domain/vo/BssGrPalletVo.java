package jp.nasta.pms.externalwarehouse.biz.domain.vo;

import jp.nasta.pms.common.biz.domain.entity.BssGrPalletDetailEntity;
import jp.nasta.pms.common.biz.domain.entity.BssGrPalletEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serial;
import java.util.List;

/**
 * パレット 表示用情報 (bss_gr_pallet)
 *
 * @author nextosd
 */
@EqualsAndHashCode(callSuper = true)
@Data
public class BssGrPalletVo extends BssGrPalletEntity {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 明細のロケ番。複数あるときはカンマ区切り
     */
    private String locCd;

    /**
     * 倉庫名称
     */
    private String whNm;

    /**
     * 担当者名
     */
    private String assigneeNm;

    /**
     * 積載明細
     */
    private List<BssGrPalletDetailEntity> details;
}
