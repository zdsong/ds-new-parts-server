package jp.nasta.pms.externalwarehouse.biz.service;

import jp.nasta.pms.common.core.domain.ImportFileErrorVo;
import jp.nasta.pms.externalwarehouse.biz.domain.bo.MastItemSearchBo;
import jp.nasta.pms.externalwarehouse.biz.domain.vo.MastItemVo;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 品目マスタ Serviceインタフェース
 *
 * @author nextosd
 */
public interface IMastItemService {

    /**
     * 品目コードで品目マスタを検索
     *
     * @param itemCode 品目コード
     * @return 品目マスタ
     */
    MastItemVo selectByItemCode(String itemCode);

    /**
     * 品目マスタを検索リスト
     *
     * @param mastItemSearchBo 検索パラメータ対象
     * @return 品目マスタリスト
     */
    List<MastItemVo> selectList(MastItemSearchBo mastItemSearchBo);

    /**
     * 品目情報を取り込む
     *
     * @param csvFile CSVファイル
     * @return エラー情報のリスト
     */
    List<ImportFileErrorVo> importCsvData(MultipartFile csvFile);

    /**
     * 納品書の画像を読む。辞書はサーバーのメモリに置き、スマホへは送らない。
     *
     * @param image 画像
     * @param multiRow true のとき表全体から品番を行ごとに返す
     * @return 1行、または品番を改行でつないだ文字列
     */
    String readDeliveryNote(byte[] image, boolean multiRow);
}
