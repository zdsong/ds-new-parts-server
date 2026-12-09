package jp.nasta.pms.common.utils.uuid;

import jp.nasta.pms.common.constant.IdPrefixConstants;
import jp.nasta.pms.common.utils.StringUtils;

/**
 * ID生成器ユーティリティクラス
 *
 * @author nextosd
 */
public class IdUtils {
    /**
     * ランダムなUUIDを取得するためのSnowflakeIdWorkerインスタンス
     */
    private static final SnowflakeIdWorker SNOWFLAKE_ID_WORKER = new SnowflakeIdWorker();

    /**
     * Snowflakeアルゴリズムを使用してユニークなIDを取得
     *
     * @return Snowflakeアルゴリズムを使用して生成されたユニークなID
     */
    public static long nextId() {
        return SNOWFLAKE_ID_WORKER.nextId();
    }

    /**
     * Snowflakeアルゴリズムを使用してユニークなIDを取得
     *
     * @return Snowflakeアルゴリズムを使用して生成されたユニークなID
     */
    public static String nextIdStr() {
        return String.valueOf(SNOWFLAKE_ID_WORKER.nextId());
    }

    /**
     * Snowflakeアルゴリズムを使用してユニークなIDを取得
     *
     * @return Snowflakeアルゴリズムを使用して生成されたユニークなID
     */
    public static String nextIdStr(String prefix) {
        if (StringUtils.isEmpty(prefix)) {
            return IdPrefixConstants.COMMON_ID.concat(String.valueOf(SNOWFLAKE_ID_WORKER.nextId()));
        } else {
            return prefix.concat(String.valueOf(SNOWFLAKE_ID_WORKER.nextId()));
        }
    }

    /**
     * 明細バーコードを採番する。13桁の数字で、同じ値は繰り返さない。
     *
     * @return 13桁のバーコード
     */
    public static String nextBarcode13() {
        return SNOWFLAKE_ID_WORKER.nextBarcode13();
    }
}
