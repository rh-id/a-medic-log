package m.co.rh.id.a_medic_log.app.provider.command;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;

import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;
import m.co.rh.id.a_medic_log.app.model.AdherenceReport;
import m.co.rh.id.a_medic_log.app.provider.component.AdherenceReportGenerator;
import m.co.rh.id.aprovider.Provider;
import m.co.rh.id.aprovider.ProviderValue;

/**
 * Thin command wrapper over {@link AdherenceReportGenerator}: moves the
 * generator's blocking report generation onto the provider executor and
 * exposes it as a Single.
 */
public class GetAdherenceReportCmd {
    private ProviderValue<AdherenceReportGenerator> mGenerator;
    private ProviderValue<ExecutorService> mExecutorService;

    public GetAdherenceReportCmd(Provider provider) {
        mGenerator = provider.lazyGet(AdherenceReportGenerator.class);
        mExecutorService = provider.lazyGet(ExecutorService.class);
    }

    public Single<AdherenceReport> execute(long profileId, int rangeDays) {
        return Single.fromCallable(() -> mGenerator.get().generate(profileId, rangeDays))
                .subscribeOn(Schedulers.from(mExecutorService.get()));
    }

    /**
     * Generate several ranges from ONE shared catch-up + profile lookup. The
     * occurrence and intake queries are re-run per range (each needs its own
     * [from,to] bounds); only the catch-up, profile lookup and medicine map
     * are shared. The returned reports are in the same order as
     * {@code rangeDays}.
     */
    public Single<ArrayList<AdherenceReport>> execute(long profileId, List<Integer> rangeDays) {
        return execute(profileId, rangeDays, Collections.emptyList());
    }

    /**
     * As above, but the ranges in {@code inProgressRangeDays} use the
     * calendar/in-progress calculation (due doses still inside their ±3h
     * window render IN_PROGRESS instead of MISSED).
     */
    public Single<ArrayList<AdherenceReport>> execute(long profileId, List<Integer> rangeDays,
                                                      List<Integer> inProgressRangeDays) {
        return Single.fromCallable(() -> mGenerator.get()
                .generate(profileId, rangeDays, inProgressRangeDays))
                .subscribeOn(Schedulers.from(mExecutorService.get()));
    }
}
