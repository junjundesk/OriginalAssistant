package fun.qianxiao.originalassistant.manager;

import androidx.annotation.NonNull;

import fun.qianxiao.originalassistant.R;
import fun.qianxiao.originalassistant.appquery.GooglePlayAppQuerier;
import fun.qianxiao.originalassistant.appquery.IQuery;
import fun.qianxiao.originalassistant.appquery.StoreAppQuerier;
import fun.qianxiao.originalassistant.appquery.StorePage;

public class AppQueryManager {
    private static final AppQueryManager INSTANCE = new AppQueryManager();

    private AppQueryManager() {
    }

    public static AppQueryManager getInstance() {
        return INSTANCE;
    }

    // Keep ordinals stable: the preference stores the selected channel's index.
    public enum AppQueryChannel {
        GOOGLE_PLAY("Google Play", R.drawable.logo_google_play, null),
        APKPURE("APKPure", R.drawable.ic_svg_game, StorePage.APKPURE),
        APKCOMBO("APKCombo", R.drawable.ic_svg_game, StorePage.APKCOMBO);

        private final String commonName;
        private final int iconRes;
        private final StorePage page;

        AppQueryChannel(String commonName, int iconRes, StorePage page) {
            this.commonName = commonName;
            this.iconRes = iconRes;
            this.page = page;
        }

        public IQuery createQuerier() {
            return page == null ? new GooglePlayAppQuerier() : new StoreAppQuerier(this, page);
        }

        public String getCommonName() {
            return commonName;
        }

        public int getIconRes() {
            return iconRes;
        }

        @NonNull
        @Override
        public String toString() {
            return commonName;
        }
    }

    public void query(String appName, String packageName, IQuery.OnAppQueryListener listener) {
        queryNext(AppQueryChannel.values(), 0, appName, packageName, listener);
    }

    // Each querier already runs on the IO scheduler and delivers one result on the main thread.
    private void queryNext(AppQueryChannel[] channels, int index, String appName, String packageName,
                           IQuery.OnAppQueryListener listener) {
        channels[index].createQuerier().query(appName, packageName, (code, message, result) -> {
            if (code == IQuery.OnAppQueryListener.QUERY_CODE_SUCCESS) {
                listener.onResult(code, message, result);
            } else if (index + 1 < channels.length) {
                queryNext(channels, index + 1, appName, packageName, listener);
            } else {
                listener.onResult(code, "所有应用信息渠道均获取失败：" + message, null);
            }
        });
    }
}
