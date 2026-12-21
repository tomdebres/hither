package com.tomdebres.hither.ui.settings

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tomdebres.hither.BuildConfig
import com.tomdebres.hither.R
import com.tomdebres.hither.core.ProblemReport
import com.tomdebres.hither.ui.components.FocusOnArrival
import com.tomdebres.hither.ui.theme.HitherListItem
import com.tomdebres.hither.ui.theme.HitherType
import com.tomdebres.hither.ui.theme.Metrics
import com.tomdebres.hither.ui.theme.Page
import com.tomdebres.hither.ui.theme.PageKind
import com.tomdebres.hither.ui.theme.QrCode
import com.tomdebres.hither.ui.theme.SettingsFooter
import com.tomdebres.hither.ui.theme.SettingsScaffold
import com.tomdebres.hither.ui.theme.SettingsSection
import com.tomdebres.hither.ui.theme.SettingsValueRow
import com.tomdebres.hither.ui.theme.Tokens

/**
 * Settings › Report a Problem with Hither (tvOS's `ReportView`, DECISIONS 407), laid out as Settings' other pages
 * (`SettingsScaffold`): the QR code where the mark stands; beside it the three things the form on the phone is filled in
 * with, and what to know before writing: anyone can read it, what to do without a GitHub account, and that a film's or
 * series' problem goes to the server's owner instead (Report an Issue, DECISIONS 106). Hither opens and sends nothing:
 * the person scans, writes and submits. Focus is on Done, as nothing else here does anything.
 */
@Composable
fun ReportScreen(onDone: () -> Unit, report: ProblemReport = remember { thisDevice() }) {
    val done = remember { FocusRequester() }
    FocusOnArrival(done)
    Page(PageKind.Pushed(stringResource(R.string.report_problem), titleTag = "report heading")) {
        SettingsScaffold(
            picture = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    QrCode(report.link, stringResource(R.string.report_code), side = Metrics.SettingsCode, modifier = Modifier.testTag("problem code"))
                    BasicText(
                        stringResource(R.string.report_scan),
                        style = HitherType.Body.copy(color = Tokens.Text, fontWeight = FontWeight.SemiBold),
                        modifier = Modifier.testTag("problem code caption"),
                    )
                }
            },
        ) {
            item(key = "filled in") {
                SettingsSection(
                    header = stringResource(R.string.report_filled_in),
                    headerTag = "report filled in",
                    footer = stringResource(R.string.report_public),
                    footerTag = "report public",
                ) {
                    SettingsValueRow(stringResource(R.string.app_name), report.version, tag = "report version", valueTag = "report version value")
                    SettingsValueRow(stringResource(R.string.report_device), report.device, tag = "report device", valueTag = "report device value")
                    SettingsValueRow(stringResource(R.string.report_system), report.system, tag = "report system", valueTag = "report system value")
                }
            }
            item(key = "done") {
                SettingsSection(footer = stringResource(R.string.report_no_account), footerTag = "report no account") {
                    HitherListItem(stringResource(R.string.done), onDone, Modifier.focusRequester(done), tag = "report done")
                }
            }
            item(key = "titles") { SettingsFooter(stringResource(R.string.report_titles), tag = "report titles") }
        }
    }
}

/** This Hither on this device: the version with its build, the model and Android's version. Never the device's own name
 * (Settings' "Living room TV"), which can be a person's or a room's. */
private fun thisDevice() = ProblemReport(
    version = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
    device = deviceModel(Build.MANUFACTURER, Build.MODEL),
    system = "Android ${Build.VERSION.RELEASE}",
)

/** "NVIDIA SHIELD Android TV", "Amazon AFTMM"; the maker once where the model already starts with it. */
fun deviceModel(maker: String, model: String): String =
    if (model.startsWith(maker, ignoreCase = true)) model else "$maker $model"
