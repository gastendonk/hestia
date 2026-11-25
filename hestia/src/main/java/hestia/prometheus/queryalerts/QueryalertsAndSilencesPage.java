package hestia.prometheus.queryalerts;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;

import org.pmw.tinylog.Logger;

import github.soltaufintel.amalia.web.table.Col;
import github.soltaufintel.amalia.web.table.Cols;
import github.soltaufintel.amalia.web.table.TableComponent;
import hestia.HestiaWebapp;
import hestia.base.IBranch;
import hestia.config.HestiaConfig;
import hestia.environment.Environment;
import hestia.prometheus.alert.AlertGroup;
import hestia.prometheus.alert.rule.AlertRule;
import hestia.prometheus.silences.PrometheusSilencesService;
import hestia.prometheus.silences.Silence;
import hestia.prometheus.silences.Silence.Matcher;
import hestia.web.base.HPage;

// TODO extend silence
public class QueryalertsAndSilencesPage extends HPage {
    private final Map<String, List<AlertGroup>> groups = new HashMap<>();
    private final IBranch b = () -> "master";
    
    @Override
    protected void execute() {
        HestiaConfig c = HestiaWebapp.config;
        List<QasAlert> queryalerts;
        List<Silence> silences;
        var sv = new PrometheusQueryAlertsService(c.getPrometheusHost());
        try {
            queryalerts = sv.queryAlerts();
        } catch (Exception e) {
            Logger.error(e.getMessage());
            queryalerts = new ArrayList<>();
        }
        var sisv = new PrometheusSilencesService(c.getAlertmanagerHost());
        
        if (isPOST()) { // Stummschalten Button
            String[] selectedIds = ctx.req.queryParamsValues("ids");
            
            if (selectedIds != null && selectedIds.length > 0) {
                silence(selectedIds, queryalerts, sisv);
            }

            ctx.redirect("/qas");
        } else {
            try {
                silences = sisv.getActiveSilences();
            } catch (Exception e) {
                Logger.error(e.getMessage());
                silences = new ArrayList<>();
            }
            sv.whatAlertsAreSilenced(queryalerts, silences);
            // load all alert groups
            var groupDAO = c.alertGroupDAO(b);
            for (Environment env : c.environmentDAO(b).load()) {
                groups.put(env.getId(), groupDAO.load(env.getId()));
            }
            
            header(n("QueryAlertsandSilences"));
            put("appTitle", esc(HestiaWebapp.config.getTitle()));
            queryalerts(queryalerts);
            silences(silences);
        }
    }

    private void queryalerts(List<QasAlert> queryalerts) {
        var list = list("queryalerts");
        int i = 0;
        for (QasAlert r : queryalerts) {
            var m = list.add();
            m.put("id", "k" + i++);
            m.put("name", esc(r.getAlertName()));
            m.put("link", esc(link(r.getAlertName())));
            m.put("state", esc(r.getAlertState()));
            m.put("isFiSi", PrometheusQueryAlertsService.FIRING_SILENCED.equals(r.getAlertState()));
            m.put("ts", esc(r.getFormattedTimestamp()));
            m.put("instance", esc(r.getInstance()));
            m.put("channel", esc(r.getChannel()));
            m.put("url", esc(r.getUrl()));
            m.put("labels", esc(r.getLabels()));
        }
        Cols cols = Cols.of(
                new Col("", "<input name=\"ids\" value=\"{{i.id}}\" type=\"checkbox\"{{if not i.isFiSi}} checked{{/if}}></input>"),
                new Col("Name", "{{if i.link}}<a href=\"{{i.link}}\" title=\"{{i.labels}}\">{{i.name}}</a>"
                        + "{{else}}<span title=\"{{i.labels}}\">{{i.name}}</span>{{/if}}").sortable("name"),
                Col.si(n("Instance"), "instance"),
                Col.si("URL", "url"),
                Col.si(n("State"), "state"),
                Col.si(n("Seit"), "ts"),
                Col.si(n("Channel"), "channel")
                );
        put("table1", new TableComponent("wauto", cols, model, "queryalerts"));
        putSize("n1", list);
    }

    private String link(String alert) {
        String ret = ""; // Alarmregel nicht gefunden
        if (!HestiaWebapp.config.isCustomer()) {
            for (Entry<String, List<AlertGroup>> e : groups.entrySet()) {
                var pre = "/" + b.getBranch() + "/alert-rule/" + e.getKey() + "/";
                for (AlertGroup group : e.getValue()) {
                    for (AlertRule rule : group.getRules()) {
                        if (rule.getAlert().equalsIgnoreCase(alert)) {
                            if (ret.isEmpty()) {
                                ret = pre + group.getId() + "/" + rule.getId() + "/edit";
                            } else {
                                return ""; // Alarmregel ist mehrdeutig, dann kein Link liefern
                            }
                        }
                    }
                }
            }
        }
        return ret;
    }

    private void silences(List<Silence> silences) {
        var list = list("silences");
        for (Silence s : silences) {
            var m = list.add();
            m.put("id", esc(s.getId()));
            m.put("c", esc(s.getCreatedBy()));
            m.put("co", esc(s.getComment()));
            m.put("m", esc(s.getMatchersString()));
            m.put("s", esc(s.getStatus() == null ? "" : s.getStatus().getState()));
            m.put("end", esc(s.getEndsAt().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss"))));
        }
        Cols cols = Cols.of(
                Col.si("Created by", "c"),
                Col.si("Comment", "co"),
                Col.si("State", "s"),
                Col.si("End", "end"),
                Col.si("Matcher", "m"),
                new Col("", "<a href=\"/qas/expire-silence/{{i.id}}\" class=\"btn btn-xs btn-danger\""
                        + " title=\"{{N.Delete}}\"><i class=\"fa fa-trash-o\"></i></a>")
                );
        put("table2", new TableComponent("wauto", cols, model, "silences"));
        putSize("n2", list);
    }

    private void silence(String[] idList, List<QasAlert> alerts, PrometheusSilencesService sv) {
        long end = Long.valueOf(ctx.formParam("end"));
        if (end < 1) {
            end = 1;
        }
        
        Set<String> names = new HashSet<>();
        for (String id : idList) {
            var a = alerts.get(Integer.valueOf(id.substring(1)));
            names.add(a.getAlertName());
        }
        for (String name : names) {
            List<Matcher> matchers = List.of(new Matcher("alertname", name));
            sv.createSilence(name, "Silence created by Hestia", end, matchers);
        }
    }
}
