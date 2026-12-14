package jp.nasta.pms.web.controller.system;

import jp.nasta.pms.common.annotation.Anonymous;
import jp.nasta.pms.common.core.domain.AjaxResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理画面用の参照情報を返すコントローラー
 *
 * @author nextosd
 */
@RestController
public class AdminDataController
{
    /**
     * システムバージョン情報を取得する
     *
     * @return バージョン情報
     */
    @Anonymous
    @GetMapping("/api/system/version")
    public AjaxResult version()
    {
        String version = getClass().getPackage().getImplementationVersion();
        if (version == null)
        {
            version = "1.0.0";
        }
        AjaxResult ajax = AjaxResult.success();
        java.util.Map<String, Object> info = new java.util.HashMap<>();
        info.put("appName", "external-warehouse");
        info.put("version", version);
        info.put("javaVersion", System.getProperty("java.version"));
        ajax.put("data", info);
        return ajax;
    }
}
