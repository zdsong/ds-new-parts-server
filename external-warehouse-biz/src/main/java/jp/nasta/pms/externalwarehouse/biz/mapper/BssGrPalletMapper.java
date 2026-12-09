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
     * 未印刷の積載明細だけ削除する
     *
     * @param palletNo パレット番号
     * @return 削除件数
     */
    int deleteUnprintedDetails(@Param("palletNo") String palletNo);

    /**
     * 指定した支番を印刷済みにする
     *
     * @param palletNo    パレット番号
     * @param palletSubNo 支番
     * @param printedFlg  印刷フラグ
     * @param updateTime  更新日時
     * @param updateBy    更新者
     * @param updatePgId  更新プログラムＩＤ
     * @return 更新件数
     */
    int updateDetailPrintedFlg(@Param("palletNo") String palletNo,
                               @Param("palletSubNo") String palletSubNo,
                               @Param("printedFlg") String printedFlg,
                               @Param("updateTime") Date updateTime,
                               @Param("updateBy") String updateBy,
                               @Param("updatePgId") String updatePgId);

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
                           @Param("palletSubNo") String palletSubNo,
                           @Param("palletStatus") String palletStatus,
                           @Param("fromStatus") String fromStatus,
                           @Param("inboundDate") String inboundDate,
                           @Param("updateTime") Date updateTime,
                           @Param("updateBy") String updateBy,
                           @Param("updatePgId") String updatePgId);

    /**
     * 明細バーコードからパレット番号を引く
     *
     * @param barcode 13桁バーコード
     * @return パレット番号。無いときは null
     */
    String selectPalletNoByBarcode(@Param("barcode") String barcode);

    /**
     * 明細バーコードが既に使われている件数
     *
     * @param barcode 13桁バーコード
     * @return 件数
     */
    int countByDetailBarcode(@Param("barcode") String barcode);

    /**
     * パレットと品目から支番のバーコードを1件返す
     *
     * @param palletNo パレット番号
     * @param itemCode 品目コード
     * @return バーコード。無いときは null
     */
    String selectBarcodeByPalletAndItem(@Param("palletNo") String palletNo,
                                        @Param("itemCode") String itemCode);

    /**
     * 庫内移動でパレットのロケを更新する。入庫日は変えない
     *
     * @param entity パレット（palletNo、locCd、zoneCd と更新項目）
     * @return 更新件数
     */
    int updateLocation(BssGrPalletEntity entity);

    /**
     * 入庫したロケをパレットへ反映する。入庫日は明細に書く
     *
     * @param entity パレット（palletNo、locCd、zoneCd と更新項目）
     * @return 更新件数
     */
    int updateInboundPlace(BssGrPalletEntity entity);
}
