package org.telegram.ui;

import android.content.Context;
import android.net.Uri;
import android.view.View;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.telegram.messenger.PicogramPremium;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;

/** Picogram Store: sayt ilova ichida ochiladi, t.me havolalari shu akkauntda ishlaydi. */
public class PicogramStoreActivity extends BaseFragment {
    private WebView web;

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(org.telegram.messenger.R.drawable.ic_ab_back);
        actionBar.setTitle("Picogram Store");
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) finishFragment();
            }
        });
        web = new WebView(context);
        web.getSettings().setJavaScriptEnabled(true);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (PicogramPremium.storeUrl().startsWith("https://" + uri.getHost() + "/")) return false;
                Browser.openUrl(getParentActivity(), uri);
                return true;
            }
        });
        web.loadUrl(PicogramPremium.storeUrl() + "?id=" + getUserConfig().getClientUserId()
                + "&lang=" + org.telegram.messenger.LocaleController.getInstance().getCurrentLocale().getLanguage());
        fragmentView = web;
        return fragmentView;
    }

    @Override
    public void onFragmentDestroy() {
        if (web != null) web.destroy();
        web = null;
        super.onFragmentDestroy();
    }
}
