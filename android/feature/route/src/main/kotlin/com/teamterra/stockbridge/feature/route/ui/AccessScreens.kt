package com.teamterra.stockbridge.feature.route.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.teamterra.stockbridge.feature.onboarding.MainButton
import com.teamterra.stockbridge.feature.onboarding.OnboardingPage
import com.teamterra.stockbridge.feature.onboarding.PageBody
import com.teamterra.stockbridge.feature.onboarding.PageTitle
import com.teamterra.stockbridge.feature.onboarding.SignInScreen
import com.teamterra.stockbridge.feature.route.R
import com.teamterra.stockbridge.feature.route.data.RouteAccess

/** Phone and code for the delivery partner. The shop app's sign-in page, with the driver's line under the title. */
@Composable
fun DeliverySignIn(vm: DeliverySignInViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    SignInScreen(
        ui = ui,
        onSend = vm::requestCode,
        onVerify = vm::verifyCode,
        onChangeNumber = vm::changeNumber,
        body = stringResource(R.string.rt_signin_body),
        demoPhone = "90000 00003"
    )
}

/** Signed in, but this app can't show a route: another role, or no route assigned. One way out: sign out. */
@Composable
fun AccessProblem(access: RouteAccess, onSignOut: () -> Unit) {
    val wrongRole = access == RouteAccess.WrongRole
    OnboardingPage(buttons = { MainButton(stringResource(R.string.rt_sign_out), onSignOut) }) {
        PageTitle(stringResource(if (wrongRole) R.string.rt_wrong_role_title else R.string.rt_no_route_title))
        PageBody(stringResource(if (wrongRole) R.string.rt_wrong_role_body else R.string.rt_no_route_body))
    }
}
