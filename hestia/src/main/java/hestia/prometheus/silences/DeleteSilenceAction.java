package hestia.prometheus.silences;

import hestia.HestiaWebapp;
import hestia.web.base.HAction;

public class DeleteSilenceAction extends HAction {

    @Override
    protected void execute() {
        String id = ctx.pathParam("id");

        PrometheusSilencesService sv = new PrometheusSilencesService(HestiaWebapp.config.getAlertmanagerHost());
        if ("_all".equals(id)) {
            sv.expireAllSilences();
        } else {
            sv.expireSilence(id);
        }

        ctx.redirect("/qas");
    }
}
