package jp.nasta.pms.common.biz.enums;

/**
 * 農家 プログラムＩＤ
 */
public enum ExternalWarehousePgIdEnum {

    N001("N001","ログイン"),
    N002("N002","パスワードを忘れた方"),
    N003("N003","認証コード入力"),
    N004("N004","パスワード登録"),
    N005("N005","ダッシュボード"),
    N018("N018","メニュー"),
    P303("P303","パレット番号発番"),
    SP301("SP301","パレット番号発番"),
    SP304("SP304","パレット番号一覧"),
    SP305("SP305","パレット情報詳細"),
    P305("S305","パレット情報詳細"),
    P401("P401","移動依頼（出庫）"),
    P404("P404","移動依頼（出庫）詳細"),
    P407("P407","移動情報詳細"),
    SP401("SP401","ロケ入庫登録"),
    SP501("SP501","ロケ出庫登録"),
    P601("P601","ロケ番一覧"),
    P602("P602","ロケ番新規登録"),
    P603("P603","ロケ番更新"),
    P604("P604","ユーザー倉庫関係設定"),
    SP701("SP701","倉庫内移動");

    private final String code;
    private final String info;

    ExternalWarehousePgIdEnum(String code, String info)
    {
        this.code = code;
        this.info = info;
    }

    public String getCode()
    {
        return code;
    }

    public String getInfo()
    {
        return info;
    }
}
