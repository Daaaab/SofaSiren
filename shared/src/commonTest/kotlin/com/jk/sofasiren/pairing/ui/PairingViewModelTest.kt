package com.jk.sofasiren.pairing.ui

import com.jk.sofasiren.pairing.domain.DeviceCredentials
import com.jk.sofasiren.pairing.domain.DeviceForgottenException
import com.jk.sofasiren.pairing.domain.Peer
import com.jk.sofasiren.pairing.domain.ServerUnreachableException
import com.jk.sofasiren.pairing.domain.SignalNotSentException
import com.jk.sofasiren.pairing.domain.SignalType
import com.jk.sofasiren.pairing.ui.model.PairMode
import com.jk.sofasiren.pairing.ui.model.WizardStep
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class PairingViewModelTest {

    private val repository = FakePairingRepository()
    private val pushTokens = FakePushTokenSource()
    private val credentials = DeviceCredentials("dev_1", "secret")
    private val peer = Peer("dev_2", "Anna's Phone", "android")

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun registeredViewModel(): PairingViewModel {
        repository.savedCredentials = credentials
        return PairingViewModel(repository, pushTokens)
    }

    private fun pairedViewModel(): PairingViewModel {
        repository.savedPeer = peer
        repository.servicePeer = peer
        return registeredViewModel()
    }

    @Test
    fun startsAtRegisterWhenNothingIsSaved() {
        val viewModel = PairingViewModel(repository, pushTokens)

        assertTrue(viewModel.state.value.isLoaded)
        assertEquals(WizardStep.Register, viewModel.state.value.step)
    }

    @Test
    fun savedCredentialsSkipRegister() {
        assertEquals(WizardStep.Pair, registeredViewModel().state.value.step)
    }

    @Test
    fun savedPeerGoesStraightToSignal() {
        assertEquals(WizardStep.Signal, pairedViewModel().state.value.step)
    }

    @Test
    fun registeringMovesToPair() {
        val viewModel = PairingViewModel(repository, pushTokens)

        viewModel.onAction(PairingAction.Register)

        assertEquals(WizardStep.Pair, viewModel.state.value.step)
    }

    @Test
    fun showingACodeCreatesItOnce() {
        val viewModel = registeredViewModel()

        viewModel.onAction(PairingAction.SelectPairMode(PairMode.ShowCode))
        viewModel.onAction(PairingAction.SelectPairMode(null))
        viewModel.onAction(PairingAction.SelectPairMode(PairMode.ShowCode))

        assertEquals(1, repository.createdCodes)
        assertEquals("CODE0001", viewModel.state.value.pairingCode)
    }

    @Test
    fun codeExpiresAfterItsLifetime() = runTest {
        repository.codeLifetimeSeconds = 60
        val viewModel = registeredViewModel()

        viewModel.onAction(PairingAction.SelectPairMode(PairMode.ShowCode))
        advanceTimeBy(59_000)
        runCurrent()
        assertFalse(viewModel.state.value.codeExpired)

        advanceTimeBy(2_000)
        runCurrent()
        assertTrue(viewModel.state.value.codeExpired)
    }

    @Test
    fun expiredCodeIsReplacedByANewOne() = runTest {
        repository.codeLifetimeSeconds = 60
        val viewModel = registeredViewModel()
        viewModel.onAction(PairingAction.SelectPairMode(PairMode.ShowCode))
        advanceTimeBy(61_000)
        runCurrent()

        viewModel.onAction(PairingAction.CreateCode)

        assertEquals("CODE0002", viewModel.state.value.pairingCode)
        assertFalse(viewModel.state.value.codeExpired)
    }

    @Test
    fun confirmPairedWithoutAPeerSaysPairingIncomplete() {
        val viewModel = registeredViewModel()
        viewModel.onAction(PairingAction.SelectPairMode(PairMode.ShowCode))

        viewModel.onAction(PairingAction.ConfirmPaired)

        assertEquals(WizardStep.Pair, viewModel.state.value.step)
        assertEquals("Pairing incomplete", viewModel.state.value.message)
        assertEquals("CODE0001", viewModel.state.value.pairingCode)
    }

    @Test
    fun confirmPairedWithAPeerMovesToSignal() {
        val viewModel = registeredViewModel()
        viewModel.onAction(PairingAction.SelectPairMode(PairMode.ShowCode))
        repository.servicePeer = peer

        viewModel.onAction(PairingAction.ConfirmPaired)

        assertEquals(WizardStep.Signal, viewModel.state.value.step)
        assertEquals(peer, viewModel.state.value.pairedWith)
    }

    @Test
    fun confirmPairedOfflineSaysServerUnreachable() {
        val viewModel = registeredViewModel()
        repository.failure = ServerUnreachableException(RuntimeException("offline"))

        viewModel.onAction(PairingAction.ConfirmPaired)

        assertEquals(WizardStep.Pair, viewModel.state.value.step)
        assertEquals("Couldn't reach the server", viewModel.state.value.message)
    }

    @Test
    fun claimingAValidCodeMovesToSignal() {
        val viewModel = registeredViewModel()
        repository.claimablePeer = peer
        viewModel.onAction(PairingAction.ClaimInputChanged("ABCD2345"))

        viewModel.onAction(PairingAction.Claim)

        assertEquals(WizardStep.Signal, viewModel.state.value.step)
    }

    @Test
    fun claimingAnInvalidCodeKeepsTheInputAndExplains() {
        val viewModel = registeredViewModel()
        viewModel.onAction(PairingAction.ClaimInputChanged("WRONG234"))

        viewModel.onAction(PairingAction.Claim)

        assertEquals(WizardStep.Pair, viewModel.state.value.step)
        assertEquals("WRONG234", viewModel.state.value.claimInput)
        assertEquals("Code not valid or expired. Check it and try again", viewModel.state.value.message)
    }

    @Test
    fun refreshShowsAPairingMadeByTheOtherPhone() {
        val viewModel = registeredViewModel()
        repository.servicePeer = peer

        viewModel.onAction(PairingAction.Refresh)

        assertEquals(WizardStep.Signal, viewModel.state.value.step)
    }

    @Test
    fun refreshClearsASavedPeerTheServiceNoLongerHas() {
        val viewModel = pairedViewModel()
        repository.servicePeer = null

        viewModel.onAction(PairingAction.Refresh)

        assertEquals(WizardStep.Pair, viewModel.state.value.step)
        assertNull(repository.savedPeer)
    }

    @Test
    fun staleRefreshDoesNotOverwriteALaterClaim() {
        val viewModel = registeredViewModel()
        val gate = CompletableDeferred<Unit>()
        repository.refreshGate = gate
        viewModel.onAction(PairingAction.Refresh) // the service says "not paired"; the answer is held back
        repository.claimablePeer = peer
        viewModel.onAction(PairingAction.ClaimInputChanged("ABCD2345"))
        viewModel.onAction(PairingAction.Claim)

        gate.complete(Unit)

        assertEquals(WizardStep.Signal, viewModel.state.value.step)
    }

    @Test
    fun staleRefreshDoesNotUndoALaterUnpair() {
        val viewModel = pairedViewModel()
        val gate = CompletableDeferred<Unit>()
        repository.refreshGate = gate
        viewModel.onAction(PairingAction.Refresh) // the service says "paired"; the answer is held back
        viewModel.onAction(PairingAction.Unpair)

        gate.complete(Unit)

        assertEquals(WizardStep.Pair, viewModel.state.value.step)
    }

    @Test
    fun refreshOfflineKeepsTheScreenAndStaysSilent() {
        val viewModel = pairedViewModel()
        repository.failure = ServerUnreachableException(RuntimeException("offline"))

        viewModel.onAction(PairingAction.Refresh)

        assertEquals(WizardStep.Signal, viewModel.state.value.step)
        assertNull(viewModel.state.value.message)
    }

    @Test
    fun refreshWhenTheServiceForgotTheDeviceReturnsToRegister() {
        val viewModel = pairedViewModel()
        repository.failure = DeviceForgottenException()

        viewModel.onAction(PairingAction.Refresh)

        assertEquals(WizardStep.Register, viewModel.state.value.step)
        assertEquals("This device is no longer registered. Register it again.", viewModel.state.value.message)
    }

    @Test
    fun unpairingReturnsToPairButStaysRegistered() {
        val viewModel = pairedViewModel()

        viewModel.onAction(PairingAction.Unpair)

        assertEquals(WizardStep.Pair, viewModel.state.value.step)
        assertNull(viewModel.state.value.pairMode)
        assertEquals(credentials, viewModel.state.value.credentials)
    }

    @Test
    fun resettingReturnsToRegister() {
        val viewModel = pairedViewModel()

        viewModel.onAction(PairingAction.ResetDevice)

        assertEquals(WizardStep.Register, viewModel.state.value.step)
        assertNull(repository.savedCredentials)
    }

    @Test
    fun failedResetKeepsEverything() {
        val viewModel = pairedViewModel()
        repository.failure = ServerUnreachableException(RuntimeException("offline"))

        viewModel.onAction(PairingAction.ResetDevice)

        assertEquals(WizardStep.Signal, viewModel.state.value.step)
        assertEquals("Couldn't reach the server", viewModel.state.value.message)
    }

    @Test
    fun findSignalIsSentToThePeer() {
        val viewModel = pairedViewModel()

        viewModel.onAction(PairingAction.SendSignal(SignalType.FIND))

        assertEquals(listOf(SignalType.FIND), repository.sentSignals)
        assertEquals("Find signal sent to Anna's Phone", viewModel.state.value.message)
    }

    @Test
    fun aRefusedSignalShowsTheWorkersMessage() {
        val viewModel = pairedViewModel()
        repository.failure = SignalNotSentException("Not paired. Pair with another device first.")

        viewModel.onAction(PairingAction.SendSignal(SignalType.FIND))

        assertEquals("Not paired. Pair with another device first.", viewModel.state.value.message)
    }

    @Test
    fun resumingStoresThePushTokenOnTheService() {
        pushTokens.token = "fcm_token_1"
        val viewModel = registeredViewModel()

        viewModel.onAction(PairingAction.Refresh)

        assertEquals(listOf("fcm_token_1"), repository.pushTokensRegistered)
    }
}
