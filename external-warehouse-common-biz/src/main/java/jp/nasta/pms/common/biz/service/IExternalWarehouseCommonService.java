package jp.nasta.pms.common.biz.service;

import jp.nasta.pms.common.biz.domain.bo.OptionsParamBo;

import jp.nasta.pms.common.biz.domain.vo.OptionsKeyValueVo;

import java.util.List;

/**
 * 共通 Serviceインタフェース
 *
 * @author nextosd
 */
public interface IExternalWarehouseCommonService {

    /**
     * コンボボックスデータを取得する
     *
     * @param optionsParam コンボボックスパラメータ
     * @return コンボボックスリスト
     */
    public List<OptionsKeyValueVo> getCommonOptions(OptionsParamBo optionsParam);


    /**
     * コンボボックスデータ(倉庫)を取得する
     *
     * @param userName コンボボックスパラメータ
     * @return コンボボックスリスト
     */
    public List<OptionsKeyValueVo> getWarehouseCommonOptions(String userName);

    /**
     * ログインユーザーが参照できる倉庫を取得する。
     * 渡された辞書タイプの値と一致する関係がある倉庫だけを返す。
     * ユーザー種別が 90 のときは、辞書を見ずに未削除の倉庫をすべて返す。
     *
     * @param userName ログインユーザー名
     * @param dictType 辞書タイプ
     * @return 倉庫コンボボックスリスト
     */
    public List<OptionsKeyValueVo> getAccessibleWarehouseOptions(String userName, String dictType);

    /**
     * コンボボックスデータ(倉庫ロケーション)を取得する
     *
     * @param whCd 倉庫コード
     * @return コンボボックスリスト
     */
    public List<OptionsKeyValueVo> getLocationCommonOptions(String whCd);


    /**
     * パレット番号の生成
     *
     * @param classification 区分（部品は B、製品は S を先頭に付ける）
     * @return パレット番号
     */
    public String generatePalletNo(String classification);

    /**
     * パレット番号と支番から、印刷と同じパレット全番号を作る（例: B261124-001-01）
     *
     * @param palletNo    パレット番号
     * @param palletSubNo 支番
     * @return パレット全番号
     */
    public String formatPalletFullNo(String palletNo, String palletSubNo);
}
