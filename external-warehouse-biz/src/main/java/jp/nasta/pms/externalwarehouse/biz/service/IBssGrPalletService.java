package jp.nasta.pms.externalwarehouse.biz.service;

import jp.nasta.pms.common.biz.domain.entity.BssGrPalletEntity;
import jp.nasta.pms.common.biz.domain.entity.MastLocationEntity;
import jp.nasta.pms.externalwarehouse.biz.domain.bo.BssGrPalletBo;
import jp.nasta.pms.externalwarehouse.biz.domain.bo.BssGrPalletSearchBo;
import jp.nasta.pms.externalwarehouse.biz.domain.vo.BssGrPalletVo;

import java.util.List;

/**
 * パレット Serviceインタフェース (bss_gr_pallet)
 *
 * @author nextosd
 */
public interface IBssGrPalletService {

    /**
     * パレットを検索リスト
     *
     * @param searchBo 検索パラメータ
     * @return パレットリスト（積載明細を含む）
     */
    List<BssGrPalletVo> selectList(BssGrPalletSearchBo searchBo);

    /**
     * パレット番号を検索
     *
     * @param palletNo パレット番号
     * @return パレット情報（積載明細を含む）
     */
    BssGrPalletVo selectByPalletNo(String palletNo);

    /**
     * パレット番号が重複していないか確認する
     *
     * @param palletNo パレット番号
     * @return true:重複なし / false:重複あり
     */
    boolean checkPalletNoUnique(String palletNo);

    /**
     * パレット番号を発番し、パレット情報を登録する
     *
     * 採番したパレット番号は引数の bo に設定して返す。
     *
     * @param bo パレット（積載明細を含む）
     * @return 登録件数（ヘッダ）
     */
    int insertPallet(BssGrPalletBo bo);

    /**
     * パレット情報を更新する（積載明細は入れ替える）
     *
     * @param bo パレット（積載明細を含む）
     * @return 更新件数（ヘッダ）
     */
    int updatePallet(BssGrPalletBo bo);

    /**
     * パレット情報を物理削除する（積載明細も削除する）
     *
     * @param entity パレット
     * @return 削除件数（ヘッダ）
     */
    int deletePallet(BssGrPalletEntity entity);

    /**
     * 同じパレットへ次の支番の明細を追加する。パレット番号は採番しない
     *
     * @param palletNo パレット番号
     * @param bo       追加する明細と、続けて発番した備考
     * @return 採番した支番
     */
    String appendDetail(String palletNo, BssGrPalletBo bo);

    /**
     * 指定した支番の番号表を印刷済みにする。他の支番は印刷済みにしない
     *
     * @param palletNo    パレット番号
     * @param palletSubNo 支番
     * @return 更新件数。パレットまたは支番が無い場合は 0。印刷済みの場合は 1
     */
    int updatePrintedFlg(String palletNo, String palletSubNo);

    /**
     * 読み取ったロケ番が、予定倉庫（パレットの保管場所）のロケか確認する
     *
     * @param whCd  予定倉庫コード
     * @param locCd 読み取ったロケ番
     * @return ロケーション
     */
    MastLocationEntity findInboundLocation(String whCd, String locCd);

    /**
     * ロケ入庫を確定する。パレット状態を入庫にし、在庫情報詳細と在庫履歴を登録する
     *
     * @param palletNo    パレット番号
     * @param locCd       入庫ロケ
     * @param palletSubNo 入庫する支番
     */
    void receiveInbound(String palletNo, String locCd, String palletSubNo);
}
