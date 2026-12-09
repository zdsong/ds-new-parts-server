package jp.nasta.pms.externalwarehouse.biz.mapper;

import jp.nasta.pms.common.biz.domain.entity.BssGrPalletDetailEntity;
import jp.nasta.pms.common.biz.domain.entity.BssGrPalletEntity;
import jp.nasta.pms.externalwarehouse.biz.domain.bo.BssGrPalletSearchBo;
import jp.nasta.pms.externalwarehouse.biz.domain.vo.BssGrPalletVo;
import org.apache.ibatis.annotations.Param;

import java.util.Date;
import java.util.List;

/**
 * パレット Mapperインタフェース (bss_gr_pallet / bss_gr_pallet_detail)
 *
 * @author nextosd
 */
public interface BssGrPalletMapper {

    /**
     * パレットを検索リスト
     *
     * @param searchBo 検索パラメータ
     * @return パレットリスト
     */
    List<BssGrPalletVo> selectList(BssGrPalletSearchBo searchBo);

    /**
     * パレット番号を検索
     *
     * @param palletNo パレット番号
     * @return パレット情報
     */
    BssGrPalletVo selectByPalletNo(@Param("palletNo") String palletNo);

    /**
     * 積載明細を検索する
     *
     * @param palletNos パレット番号リスト
     * @return 積載明細リスト
     */
    List<BssGrPalletDetailEntity> selectDetailsByPalletNos(@Param("palletNos") List<String> palletNos);

    /**
     * パレット番号が存在するか確認する
     *
     * @param palletNo パレット番号
     * @return 件数
     */
    int countByPalletNo(@Param("palletNo") String palletNo);

    /**
     * パレットを登録
     *
     * @param entity パレット
     * @return 登録件数
     */
    int insert(BssGrPalletEntity entity);

    /**
     * パレットを更新（楽観的排他制御）
     *
     * @param entity パレット
     * @return 更新件数
     */
    int update(BssGrPalletEntity entity);

    /**
     * パレットを物理削除
     *
     * @param palletNo パレット番号
     * @return 削除件数
     */
    int deletePhysically(@Param("palletNo") String palletNo);

    /**
     * 未印刷のパレットを印刷済みに更新する
     *
     * @param entity パレット（palletNo、printedFlg と更新項目を設定する）
     * @return 更新件数
     */
    int updatePrintedFlg(BssGrPalletEntity entity);

    /**
     * 積載明細を登録
     *
     * @param entity パレット明細
     * @return 登録件数
     */
    int insertDetail(BssGrPalletDetailEntity entity);

    /**
     * 積載明細をパレット番号単位で削除する
     *
     * @param palletNo パレット番号
     * @return 削除件数
     */
    int deleteDetailsByPalletNo(@Param("palletNo") String palletNo);

    /**
     * 作成中の積載明細を入庫状態へ更新する
     *
     * @param palletNo     パレット番号
     * @param palletStatus 更新後のパレット状態
     * @param fromStatus   更新前のパレット状態
     * @param updateTime   更新日時
     * @param updateBy     更新者
     * @param updatePgId   更新プログラムＩＤ
     * @return 更新件数
     */
    int updateDetailStatus(@Param("palletNo") String palletNo,
                           @Param("palletStatus") String palletStatus,
                           @Param("fromStatus") String fromStatus,
                           @Param("updateTime") Date updateTime,
                           @Param("updateBy") String updateBy,
                           @Param("updatePgId") String updatePgId);

    /**
     * 庫内移動でパレットのロケを更新する。入庫日は変えない
     *
     * @param entity パレット（palletNo、locCd、zoneCd と更新項目）
     * @return 更新件数
     */
    int updateLocation(BssGrPalletEntity entity);

    /**
     * 入庫したロケと入庫日をパレットへ反映する
     *
     * @param entity パレット（palletNo、locCd、zoneCd、inboundDate と更新項目）
     * @return 更新件数
     */
    int updateInboundPlace(BssGrPalletEntity entity);
}
