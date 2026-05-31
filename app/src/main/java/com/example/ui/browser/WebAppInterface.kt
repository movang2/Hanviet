package com.example.ui.browser

import android.webkit.JavascriptInterface
import com.example.ui.browser.BrowserViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

class WebAppInterface(
    private val scope: CoroutineScope,
    private val viewModel: BrowserViewModel,
    private val onTranslateBatch: (String) -> Unit
) {
    @JavascriptInterface
    fun onTextBatchExtracted(jsonList: String) {
        scope.launch {
            val results = viewModel.translateWebElements(jsonList)
            onTranslateBatch(results)
        }
    }

    @JavascriptInterface
    fun onReaderSourceExtracted(blocksJson: String) {
        scope.launch {
            viewModel.loadReaderContent(blocksJson)
        }
    }

    @JavascriptInterface
    fun onTranslationFinished(count: Int) {
        viewModel.onWebTranslationFinished(count)
    }
}
