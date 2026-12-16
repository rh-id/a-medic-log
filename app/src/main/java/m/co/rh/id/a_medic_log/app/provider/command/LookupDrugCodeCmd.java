package m.co.rh.id.a_medic_log.app.provider.command;

import java.util.concurrent.ExecutorService;

import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;
import m.co.rh.id.a_medic_log.app.provider.component.DrugLookupService;
import m.co.rh.id.aprovider.Provider;
import m.co.rh.id.aprovider.ProviderValue;

/**
 * Thin Rx wrapper around {@link DrugLookupService#lookup(String)}, the
 * service owns the whole lookup pipeline (toggle policy, cache, network),
 * this command only moves it onto the shared executor thread.
 */
public class LookupDrugCodeCmd {
    protected ProviderValue<ExecutorService> mExecutorService;
    protected ProviderValue<DrugLookupService> mDrugLookupService;

    public LookupDrugCodeCmd(Provider provider) {
        mExecutorService = provider.lazyGet(ExecutorService.class);
        mDrugLookupService = provider.lazyGet(DrugLookupService.class);
    }

    public Single<DrugLookupService.LookupResult> execute(String scannedCode) {
        return Single.fromCallable(() ->
                        mDrugLookupService.get().lookup(scannedCode))
                .subscribeOn(Schedulers.from(mExecutorService.get()));
    }
}
