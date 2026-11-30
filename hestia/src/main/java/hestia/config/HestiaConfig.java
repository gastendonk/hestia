package hestia.config;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.pmw.tinylog.Logger;

import github.soltaufintel.amalia.base.StringService;
import github.soltaufintel.amalia.web.config.IConfig;
import hestia.base.IBranch;
import hestia.environment.EnvironmentDAO;
import hestia.git.GitRepository;
import hestia.grafana.GrafanaDAO;
import hestia.grafana.GrafanaService;
import hestia.otc.model.MonitoredTargetDAO;
import hestia.otc.model.SecretDAO;
import hestia.persist.FileRepository;
import hestia.persist.IRepository;
import hestia.prometheus.alert.AlertGroupDAO;
import hestia.prometheus.alert.rule.AlertRuleDAO;

public class HestiaConfig {
    /** built-in default version */
    public static final String OTELCOLVERSION = "0.159.0";
    private IConfig config;
    private final Map<String, IRepository> repositories = new HashMap<>();
    private final String title;
    private final String repo;
    private final File baseFolder; // TODO rename to baseDir
    /** "1": instance is in cloud mode, value: address of cloud instance */
    private final String cloud;
    private final String otelcolContribDownloadUrl;
    private final File otelcolContrib;
    /** true: otelcol-contrib should be started; false: otelcol-contrib should only be started manually. */
    private final boolean run;
    private final String prometheusHost;
    private final String alertmanagerHost;
    private final List<String> customers;
    /** Prometheus alert rules file */
    private final File alertRulesFile;
    /** OTel Collector config file */
    private final File configYaml;
    private final File configYamlForValidate;
    private final String language;
    /** true: customer mode, false: manufacturer or cloud mode */
    private final boolean customer;
    private final String customerKey;
    private final String promtool;
    private final boolean deployOnReceive;
    private final List<String> channels = new ArrayList<>();
    private final boolean grafanaAllowed;
    private final String special;
    
    public HestiaConfig(IConfig appConfig) {
        this.config = appConfig;
        title = config.get("TITLE", "Hestia");
        repo = config.get("REPO");
        baseFolder = calculateBaseFolder(repo, config);
        cloud = config.get("CLOUD");
        otelcolContribDownloadUrl = readOtelcolContribDownloadUrl();
        otelcolContrib = new File(config.get("OTELCOL", "/work/otelcol-contrib-" + config.get("OTELCOLVERSION", OTELCOLVERSION)));
        run = "1".equals(config.get("RUN", "1"));
        prometheusHost = config.get("PROMETHEUS");     // http://prometheus:9090
        alertmanagerHost = config.get("ALERTMANAGER"); // http://alertmanager:9093
        language = config.get("LANGUAGE", "en");
        customer = !"0".equals(config.get("CUSTOMER", "1"));
        customers = Arrays.asList(config.get("CUSTOMERS", "").split(","));
        customers.sort((a, b) -> a.compareToIgnoreCase(b));
        customerKey = config.get("CUSTOMERKEY");
        promtool = config.get("PROMTOOL");
        deployOnReceive = "1".equals(config.get("DEPLOY_ON_RECEIPT"));
        special = config.get("SPECIAL") == null ? "" : ("," + config.get("SPECIAL").toUpperCase() + ",");
        for (String ch : config.get("CHANNELS", "").split(",")) {
            channels.add(ch.trim());
        }
        if (channels.isEmpty()) {
            channels.add("default"); // Sicherstellen, dass es stets mindestens einen Channel gibt.
        }
        
        // /work: working directory, exchange files with other containers
        alertRulesFile = new File(config.get("ALERTRULESFILE", "/work/rules/alert-rules.yml"));
        configYaml = new File(config.get("CONFIGYAML", "/work/config.yaml"));
        configYamlForValidate = new File(config.get("CONFIGYAML_VALIDATE", "/work/validate-config.yaml"));
        grafanaAllowed = "1".equals(config.get("GRAFANA"));
    }
    
    public String readOtelcolContribDownloadUrl() {
        String url = config.get("OTELCOLURL", "https://github.com/open-telemetry/opentelemetry-collector-releases/releases/download/v{version}/otelcol-contrib_{version}_linux_amd64.tar.gz");
        if (StringService.isNullOrEmpty(url)) {
            throw new IllegalStateException("Please set env var OTELCOLURL.");
        }
        String version = config.get("OTELCOLVERSION", OTELCOLVERSION);
        if (StringService.isNullOrEmpty(version)) {
            throw new IllegalStateException("Please set env var OTELCOLVERSION.");
        } 
        Logger.info("otelcol-contrib version: " + version);
        return url.replace("{version}", version);
    }
    
    public String getTitle() {
        return title;
    }

    public String getOtelcolContribDownloadUrl() {
        return otelcolContribDownloadUrl;
    }

    public File getOtelcolContrib() {
        return otelcolContrib;
    }

    public boolean isCloud() {
        return "1".equals(cloud);
    }
    
    /**
     * @return null or addresses of cloud instances
     */
    public String getCloudInstance() {
        if (StringService.isNullOrEmpty(cloud) || "1".equals(cloud)) {
            return null;
        }
        if (cloud.contains("=")) {
            return cloud;
        } else {
            return "Cloud=" + cloud;
        }
    }
    
    public String getCloudInstanceUrl(String key) {
        String c = getCloudInstance();
        if (c != null) {
            for (String i : c.split("\\|")) {
                int o = i.indexOf("=");
                String k = i.substring(0, o);
                String url = i.substring(o + 1);
                if (key.equals(k)) {
                    return url;
                }
            }
        }
        return null;
    }

    public boolean isRun() {
        return run;
    }

    public String getPrometheusHost() {
        return prometheusHost;
    }

    public String getAlertmanagerHost() {
        return alertmanagerHost;
    }

    public List<String> getCustomers() {
        return customers;
    }

    public boolean isBURG() {
        return customers.contains("BURG");
    }

    public File getAlertRulesFile() {
        return alertRulesFile;
    }

    public File getConfigYaml() {
        return configYaml;
    }

    public File getConfigYamlForValidate() {
        return configYamlForValidate;
    }

    public String getLanguage() {
        return language;
    }
    
    public boolean isCustomer() {
        return customer;
    }
    
    public boolean isDeployOnReceive() {
        return deployOnReceive;
    }
    
    public List<String> getChannels() {
        return channels;
    }

    public EnvironmentDAO environmentDAO(IBranch branch) {
        return new EnvironmentDAO(getRepository(branch));
    }

    public MonitoredTargetDAO mtDAO(IBranch branch) {
        return new MonitoredTargetDAO(getRepository(branch));
    }
    
    public SecretDAO secretDAO(IBranch branch) {
        return new SecretDAO(getRepository(branch));
    }

    public AlertGroupDAO alertGroupDAO(IBranch branch) {
        return new AlertGroupDAO(getRepository(branch));
    }

    public AlertRuleDAO alertRuleDAO(IBranch branch) {
        return new AlertRuleDAO(alertGroupDAO(branch));
    }

    public GrafanaDAO grafanaDAO(IBranch branch) {
        return new GrafanaDAO(getRepository(branch));
    }

    public GrafanaService byGrafanaId(IBranch branch, String grafanaId) {
        var gc = grafanaDAO(branch).loadOne(grafanaId);
        return new GrafanaService(gc);
    }

    public IRepository getRepository(IBranch branch) {
        if (StringService.isNullOrEmpty(repo)) {
            IRepository ret = repositories.get("$file");
            if (ret == null) {
                ret = new FileRepository(getBaseFolder());
                repositories.put("$file", ret);
            }
            return ret;
        } else {
            String branchName = branch.getBranch();
            IRepository ret = repositories.get(branchName);
            if (ret == null) {
                var user = config.get("REPOUSER");
                check(user);
                ret = new GitRepository(repo, user, config.get("REPOMAIL"), config.get("REPOPASSWORD"), getBaseFolder(), branchName);
                repositories.put(branchName, ret);
            }
            return ret;
        }
    }

    private static File calculateBaseFolder(String repo, IConfig config) {
        String folder;
        if (StringService.isNullOrEmpty(repo)) {
            folder = config.get("DATAFOLDER");
            if (StringService.isNullOrEmpty(folder)) {
                throw new IllegalStateException("Please set env var DATAFOLDER (or REPO).");
            }
        } else {
            folder = config.get("REPOFOLDER");
            check(folder);
        }
        return new File(folder);
    }
    
    public File getBaseFolder() {
        return baseFolder;
    }
    
    private static void check(String c) {
        if (StringService.isNullOrEmpty(c)) {
            throw new IllegalStateException("Please set env vars REPOFOLDER, REPOUSER, REPOMAIL and REPOPASSWORD.");
        }
    }
    
    public String getCustomerKey() {
        return customerKey;
    }

    public String getPromtool() {
        return promtool;
    }
    
    public boolean isGrafanaAllowed() {
        return grafanaAllowed;
    }
    
    public String getSpecial() {
        return special;
    }
}
