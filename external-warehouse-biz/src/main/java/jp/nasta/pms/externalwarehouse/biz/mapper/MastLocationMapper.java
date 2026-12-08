package jp.nasta.pms.externalwarehouse.biz.mapper;

import jp.nasta.pms.common.biz.domain.entity.MastLocationEntity;
import jp.nasta.pms.common.biz.domain.entity.MastWarehouseEntity;
import jp.nasta.pms.externalwarehouse.biz.domain.bo.MastLocationSearchBo;
import jp.nasta.pms.externalwarehouse.biz.domain.vo.MastLocationVo;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * ロケーションマスタ Mapperインタフェース
 *
 * @author nextosd
 */
public interface MastLocationMapper {

    /**
     * ロケーションマスタを検索リスト
     *
     * @param searchBo 検索パラメータ
     * @return ロケーションマスタリスト
     */
    List<MastLocationVo> selectList(MastLocationSearchBo searchBo);

    /**
     * ロケーションマスタを検索
     *
     * @param id ロケーションマスタプライマリ・キー
     * @return ロケーションマスタ
     */
    MastLocationVo selectById(@Param("id") String id);

    /**
     * ロケ番に一致するロケーションを取得する（倉庫違いも含む）
     *
     * @param locCd ロケ番
     * @return ロケーション一覧
     */
    List<MastLocationEntity> selectByLocCd(@Param("locCd") String locCd);

    /**
     * 同一の倉庫コード・ロケーションコードが存在するか確認する
     *
     * @param whCd      倉庫コード
     * @param locCd     ロケーションコード
     * @param excludeId 除外するロケーションマスタID（更新時）
     * @return 件数
     */
    int countByWhCdAndLocCd(@Param("whCd") String whCd,
                            @Param("locCd") String locCd,
                            @Param("excludeId") String excludeId);

    /**
     * ロケーションマスタを登録
     *
     * @param entity ロケーションマスタ
     * @return 結果
     */
    int insert(MastLocationEntity entity);

    /**
     * ロケーションマスタを修正
     *
     * @param entity ロケーションマスタ
     * @return 結果
     */
    int update(MastLocationEntity entity);

    /**
     * ロケーションマスタを論理削除
     *
     * @param entity ロケーションマスタ
     * @return 結果
     */
    int deleteLogical(MastLocationEntity entity);

    /**
     * 倉庫名から倉庫情報を取得する
     *
     * @param whNm 倉庫名
     * @return 倉庫情報
     */
    MastWarehouseEntity selectWarehouseByNm(@Param("whNm") String whNm);
}
