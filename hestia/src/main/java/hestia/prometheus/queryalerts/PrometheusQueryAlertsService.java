package hestia.prometheus.queryalerts;

import java.util.List;

import github.soltaufintel.amalia.base.StringService;
import github.soltaufintel.amalia.rest.REST;
import hestia.prometheus.silences.Silence;

/**
 * Service for loading active alerts
 */
public class PrometheusQueryAlertsService {
    private static final String ENDPOINT = "/api/v1/alerts";
    public static final String FIRING_SILENCED = "firing/silenced";
    private final String prometheusHost;

    /**
     * @param prometheusHost e.g. "http://server:9090"
     */
    public PrometheusQueryAlertsService(String prometheusHost) {
        this.prometheusHost = prometheusHost;
    }

    public List<QasAlert> queryAlerts() {
        if (StringService.isNullOrEmpty(prometheusHost)) {
            return List.of();
        }
        var response = new REST(prometheusHost + ENDPOINT)
                .get()
                .fromJson(PrometheusAlertsResponse.class);
        
        if (response == null || response.data() == null || response.data().alerts() == null) {
            return List.of();
        }
        return response.data().alerts();
    }

    public void whatAlertsAreSilenced(List<QasAlert> alerts, List<Silence> silences) {
        for (QasAlert alert : alerts) {
            if ("firing".equals(alert.getAlertState())) {
                String x = "alertname=" + alert.getAlertName();
                for (Silence silence : silences) {
                    if (silence.getMatchersString().equals(x)) {
                        alert.setAlertState(FIRING_SILENCED);
                        break;
                    }
                }
            }
        }
    }
}
