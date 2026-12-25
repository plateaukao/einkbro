package info.plateaukao.einkbro.browser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EBWebViewClientUrlHandlingTest {

    @Test
    fun internalSchemesAllowNativeWebViewLoading() {
        assertTrue(EBWebViewClient.isWebViewInternalUrl("blob:https://muse.ai/b6fe31a3-9421-4d8c-8cf9-793ca538bc13"))
        assertTrue(EBWebViewClient.isWebViewInternalUrl("BLOB:https://example.com/1234"))
        assertTrue(EBWebViewClient.isWebViewInternalUrl("data:text/html;charset=utf-8,<h1>Hello</h1>"))
        assertTrue(EBWebViewClient.isWebViewInternalUrl("about:blank"))
        assertTrue(EBWebViewClient.isWebViewInternalUrl("about:srcdoc"))
    }

    @Test
    fun nonInternalSchemesAreNotMatched() {
        assertFalse(EBWebViewClient.isWebViewInternalUrl("https://muse.ai/library/artifacts/test"))
        assertFalse(EBWebViewClient.isWebViewInternalUrl("http://example.com"))
        assertFalse(EBWebViewClient.isWebViewInternalUrl("intent://example.com/#Intent;scheme=https;end"))
        assertFalse(EBWebViewClient.isWebViewInternalUrl("einkbro://retry"))
        assertFalse(EBWebViewClient.isWebViewInternalUrl("mailto:user@example.com"))
        assertFalse(EBWebViewClient.isWebViewInternalUrl("tel:+123456789"))
        assertFalse(EBWebViewClient.isWebViewInternalUrl("file:///data/local/tmp/test.html"))
        assertFalse(EBWebViewClient.isWebViewInternalUrl(""))
        assertFalse(EBWebViewClient.isWebViewInternalUrl("blob"))
    }
}
