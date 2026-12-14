package jp.nasta.pms.common.biz.mapper;

import jp.nasta.pms.common.biz.domain.entity.BssUserCertificationEntity;

import java.util.List;


/**
 * ユーザー認証情報 Mapperインタフェース
 *
 * @author nextosd
 */
public interface BssUserCertificationBaseMapper {

     /**
     *ユーザー認証情報を検索
     *
     * @param id ユーザー認証情報プライマリ・キー
     * @return ユーザー認証情報
     */
    public BssUserCertificationEntity selectById(String id);

     /**
     *ユーザー認証情報を検索リスト
     *
     * @param bssUserCertification ユーザー認証情報
     * @return ユーザー認証情報リスト
     */
    public List<BssUserCertificationEntity> selectList(BssUserCertificationEntity bssUserCertification);

     /**
     *ユーザー認証情報を登録
     *
     * @param bssUserCertification ユーザー認証情報
     * @return  結果
     */
    public int insert(BssUserCertificationEntity bssUserCertification);

     /**
     *ユーザー認証情報を修正
     *
     * @param bssUserCertification ユーザー認証情報
     * @return  結果
     */
    public int update(BssUserCertificationEntity bssUserCertification);

     /**
     * ユーザー認証情報を削除
     *
     * @param id ユーザー認証情報プライマリ・キー
     * @return  結果
     */
    public int deleteById(String id);

    /**
     * ユーザー名による認証記録を廃止
     *
     * @param bssUserCertification
     * @return
     */
    int deleteLogicByUserName(BssUserCertificationEntity bssUserCertification);

    /**
     * IDによる認証記録を廃止
     *
     * @param bssUserCertification
     * @return
     */
    int deleteLogicById(BssUserCertificationEntity bssUserCertification);
}
