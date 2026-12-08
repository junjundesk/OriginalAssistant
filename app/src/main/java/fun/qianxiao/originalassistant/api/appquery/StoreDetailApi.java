package fun.qianxiao.originalassistant.api.appquery;

import io.reactivex.rxjava3.core.Observable;
import okhttp3.ResponseBody;
import retrofit2.http.GET;
import retrofit2.http.Headers;
import retrofit2.http.Url;

public interface StoreDetailApi extends AppQueryaApi {
    @Headers("App-Query: true")
    @GET
    Observable<ResponseBody> detail(@Url String url);
}
