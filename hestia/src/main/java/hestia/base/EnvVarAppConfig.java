package hestia.base;

import java.util.List;

import github.soltaufintel.amalia.base.StringService;
import github.soltaufintel.amalia.web.config.IAppConfig;

public class EnvVarAppConfig implements IAppConfig {

    @Override
    public String get(String key, String defaultValue) {
        return switch (key) {
        case "app.name" -> getenv("APPNAME", "Hestia");
        case "port" -> getenv("PORT", "8080");
        case "development" -> getenv("DEVELOPMENT", "false");
        default -> getenv(key, defaultValue);
        };
    }

    public static String getenv(String key, String defaultValue) {
        String value = System.getenv(key);
        return StringService.isNullOrEmpty(value) ? defaultValue : value;
    }

    @Override
    public List<String> getList(String key) {
        throw new UnsupportedOperationException();
    }

    @Override
    public String getFilename() {
        return "[env vars]";
    }

    @Override
    public int getPort() {
        int de = 8080;
        String p = System.getenv("PORT");
        if (p != null && !p.isBlank()) {
            de = Integer.parseInt(p);
        }
        return getInt("port", de);
    }

    @Override
    public List<Integer> getPorts() {
        return null;
    }
}
