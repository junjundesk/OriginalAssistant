package fun.qianxiao.originalassistant.appquery;

import java.io.IOException;

import fun.qianxiao.originalassistant.api.appquery.StoreDetailApi;
import fun.qianxiao.originalassistant.bean.AnalysisResult;
import fun.qianxiao.originalassistant.manager.AppQueryManager.AppQueryChannel;
import io.reactivex.rxjava3.core.Observable;
import okhttp3.ResponseBody;

public final class StoreAppQuerier extends AbstractAppQuerier<StoreDetailApi, ResponseBody> {
    private final AppQueryChannel channel;
    private final StorePage page;

    public StoreAppQuerier(AppQueryChannel channel, StorePage page) {
        this.channel = channel;
        this.page = page;
    }

    @Override
    protected AppQueryChannel getFromChannel() {
        return channel;
    }

    @Override
    protected String getApiName() {
        return channel.getCommonName();
    }

    @Override
    protected Observable<ResponseBody> search(String appName, String packageName) {
        return Observable.defer(() -> {
            String initialUrl = page.detailUrl(packageName);
            Observable<ResponseBody> detail = getApi().detail(initialUrl);
            if (page != StorePage.APKCOMBO) return detail;
            return detail.onErrorResumeNext(error -> {
                if (!(error instanceof retrofit2.HttpException)) return Observable.error(error);
                int status = ((retrofit2.HttpException) error).code();
                if (status != 404 && status != 410) return Observable.error(error);
                return getApi().detail(StorePage.comboSearchUrl(packageName))
                        .flatMap(body -> {
                            String url = StorePage.comboSearchMatch(body.string(), packageName);
                            if (url == null || url.equals(initialUrl)) return Observable.error(error);
                            return getApi().detail(url);
                        });
            });
        });
    }

    @Override
    protected Observable<ResponseBody> searchResponseAnalysisAndDetail(ResponseBody response, AnalysisResult result) {
        return Observable.just(response);
    }

    @Override
    protected void detailResponseAnalysis(ResponseBody response, AnalysisResult result) {
        try {
            page.parse(response.string(), result.getAppQueryResult());
            result.setSuccess(true);
        } catch (IOException e) {
            result.setErrorMsg(getApiName() + ": " + e.getMessage());
        }
    }
}
