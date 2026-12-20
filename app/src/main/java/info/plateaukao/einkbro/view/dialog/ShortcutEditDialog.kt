package info.plateaukao.einkbro.view.dialog

import android.app.Activity
import android.graphics.Bitmap
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Text
import androidx.compose.material.TextFieldDefaults
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import info.plateaukao.einkbro.R
import info.plateaukao.einkbro.unit.HelperUnit
import info.plateaukao.einkbro.view.compose.MyTheme
import info.plateaukao.einkbro.view.dialog.compose.ThemedCheckbox

class ShortcutEditDialog(
    private val activity: Activity,
    private val title: String,
    private val url: String,
    private val bitmap: Bitmap?,
    private val okAction: () -> Unit,
    private val cancelAction: () -> Unit,
    initialIsWebApp: Boolean = false,
) {
    private val dialogManager: DialogManager = DialogManager(activity)

    private val titleState = mutableStateOf(title)
    private val urlState = mutableStateOf(url)
    private val isWebAppState = mutableStateOf(initialIsWebApp)
    private var userToggledWebApp = false

    fun setDetectedWebApp(detected: Boolean) {
        if (!userToggledWebApp) {
            isWebAppState.value = detected
        }
    }

    fun show() {
        val composeView = ComposeView(activity).apply {
            setViewTreeLifecycleOwner(activity as androidx.lifecycle.LifecycleOwner)
            setViewTreeSavedStateRegistryOwner(activity as androidx.savedstate.SavedStateRegistryOwner)
            setContent {
                MyTheme {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 15.dp)
                    ) {
                        OutlinedTextField(
                            value = titleState.value,
                            onValueChange = { titleState.value = it },
                            label = { Text(stringResource(R.string.dialog_title_hint)) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = TextFieldDefaults.outlinedTextFieldColors(
                                textColor = MaterialTheme.colors.onBackground,
                                cursorColor = MaterialTheme.colors.onBackground,
                            ),
                        )
                        OutlinedTextField(
                            value = urlState.value,
                            onValueChange = { urlState.value = it },
                            label = { Text(stringResource(R.string.dialog_url_hint)) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = TextFieldDefaults.outlinedTextFieldColors(
                                textColor = MaterialTheme.colors.onBackground,
                                cursorColor = MaterialTheme.colors.onBackground,
                            ),
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp)
                                .clickable {
                                    userToggledWebApp = true
                                    isWebAppState.value = !isWebAppState.value
                                },
                        ) {
                            ThemedCheckbox(
                                checked = isWebAppState.value,
                                onCheckedChange = {
                                    userToggledWebApp = true
                                    isWebAppState.value = it
                                },
                            )
                            Text(
                                text = stringResource(R.string.shortcut_open_as_web_app),
                                color = MaterialTheme.colors.onBackground,
                            )
                        }
                    }
                }
            }
        }

        dialogManager.showOkCancelDialog(
            title = activity.getString(R.string.menu_sc),
            view = composeView,
            okAction = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    createShortcut()
                }
            },
            cancelAction = { cancelAction.invoke() }
        ).allowImeForComposeContent()
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun createShortcut() {
        HelperUnit.createShortcut(
            activity,
            titleState.value.trim(),
            urlState.value.trim(),
            bitmap,
            isWebApp = isWebAppState.value,
        )
        okAction.invoke()
    }
}
