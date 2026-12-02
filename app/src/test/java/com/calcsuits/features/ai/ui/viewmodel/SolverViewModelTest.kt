package com.calcsuits.features.ai.ui.viewmodel

import android.net.Uri
import com.calcsuits.features.ai.domain.LocalMathSolverUseCase
import com.calcsuits.features.ai.ocr.OcrModelManager
import com.calcsuits.features.ai.ocr.OcrRecognitionOutput
import com.calcsuits.features.ai.ocr.OcrRepository
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale

class SolverViewModelTest {

    private class FakeOcrRepository(
        var modelReady: Boolean = true,
        var nextOutput: OcrRecognitionOutput = OcrRecognitionOutput(
            rawLatex = """\[x^{ \wedge}2-5x+6=0\]""",
            totalMs = 1900,
            preprocessMs = 80,
            encoderMs = 520,
            decoderMs = 1300,
            nativeHeapMb = 180.0,
            jvmHeapMb = 64.0,
            polarityInverted = true,
            usesKvCache = true,
            sampleSize = 2,
            generatedTokens = 12,
        ),
    ) : OcrRepository {
        var releaseCalls = 0
        var downloadCalls = 0

        override fun isModelReady(): Boolean = modelReady
        override fun isEngineLoaded(): Boolean = false

        override suspend fun downloadModels(onProgress: (OcrModelManager.DownloadProgress) -> Unit) {
            downloadCalls++
            modelReady = true
        }

        override suspend fun recognizeFromUri(uri: Uri): OcrRecognitionOutput = nextOutput

        override suspend fun recognizeFromTempFile(tempFile: File): OcrRecognitionOutput {
            tempFile.delete()
            return nextOutput
        }

        override suspend fun releaseResources() {
            releaseCalls++
        }
    }

    @Test
    fun ocrNeverEvaluatesAutomaticallyAndRequiresExplicitUserConfirmation() {
        val radFlow = MutableStateFlow(false)
        val fakeRepo = FakeOcrRepository(modelReady = true)
        val vm = SolverViewModel.createForTest(
            solverUseCase = LocalMathSolverUseCase(),
            ocrRepository = fakeRepo,
            useRadiansFlow = radFlow,
        )
        vm.updateLocale(Locale.US)

        val tempFile = File.createTempFile("solver_vm_test_", ".jpg").apply { writeBytes(byteArrayOf(1, 2)) }
        vm.registerPendingCameraCapture(tempFile)
        vm.onCameraCaptureResult(success = true)

        // MUST pause in PendingConfirmation without adding any solved record
        assertTrue(vm.state.value.records.isEmpty())
        val pending = vm.state.value.ocrState as? OcrUiState.PendingConfirmation
        assertNotNull("Expected PendingConfirmation state", pending)
        assertEquals("x^2 - 5 * x + 6 = 0", pending!!.editableExpression)
        assertTrue(pending.astValidation.ok)

        // User edits expression before confirming
        vm.onOcrDraftEdited("3x + 7 = 22")
        val edited = vm.state.value.ocrState as OcrUiState.PendingConfirmation
        assertEquals("3x + 7 = 22", edited.editableExpression)
        assertTrue(edited.astValidation.ok)
        assertTrue("Editing draft must not evaluate yet", vm.state.value.records.isEmpty())

        // Explicit user confirmation evaluates and exposes contextual 2D graph
        vm.confirmOcrExpression()
        assertEquals(OcrUiState.Idle, vm.state.value.ocrState)
        assertEquals(1, vm.state.value.records.size)
        val rec = vm.state.value.records.single()
        assertTrue(rec.fromOcr)
        assertNotNull("Linear equation in x must expose contextual 2D graph", rec.graphExpression)
    }

    @Test
    fun cancelledCameraCaptureDeletesTempFileAndDisposalReleasesNativeResources() {
        val radFlow = MutableStateFlow(false)
        val fakeRepo = FakeOcrRepository(modelReady = true)
        val vm = SolverViewModel.createForTest(
            solverUseCase = LocalMathSolverUseCase(),
            ocrRepository = fakeRepo,
            useRadiansFlow = radFlow,
        )

        val tempFile = File.createTempFile("solver_cancel_", ".jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        assertTrue(tempFile.exists())
        vm.registerPendingCameraCapture(tempFile)
        vm.onCameraCaptureResult(success = false)
        assertFalse("Cancelled camera capture temp file must be deleted immediately", tempFile.exists())
        assertEquals(OcrUiState.Idle, vm.state.value.ocrState)

        vm.onScreenDisposed()
        assertEquals(1, fakeRepo.releaseCalls)
    }

    @Test
    fun radDegSyncAffectsEvaluationAndContextualGraphVisibilityFollowsExpressionKind() {
        val radFlow = MutableStateFlow(false)
        var persistedRad: Boolean? = null
        val vm = SolverViewModel.createForTest(
            solverUseCase = LocalMathSolverUseCase(),
            ocrRepository = FakeOcrRepository(modelReady = false),
            useRadiansFlow = radFlow,
            onPersistUseRadians = {
                persistedRad = it
                radFlow.value = it
            },
        )
        vm.updateLocale(Locale.US)

        // Constant expression -> NO 2D graph button
        vm.solveQuery("125 + 35 * 2")
        assertNull(vm.state.value.records.last().graphExpression)

        // Percentage -> NO 2D graph button
        vm.solveQuery("15% de 250")
        assertNull(vm.state.value.records.last().graphExpression)

        // Quadratic equation -> YES 2D graph button
        vm.solveQuery("x^2 - 5x + 6 = 0")
        assertNotNull(vm.state.value.records.last().graphExpression)

        // Function f(x) without '=' -> YES 2D graph button
        vm.solveQuery("x^2 + 5x + 6")
        assertNotNull(vm.state.value.records.last().graphExpression)

        // Toggle DEG -> RAD persists and updates state
        assertFalse(vm.state.value.useRadians)
        vm.toggleAngleUnit()
        assertTrue(vm.state.value.useRadians)
        assertEquals(true, persistedRad)
    }

    @Test
    fun ocrCase1UnderlineMultivariablePolynomialIsClassifiedSymbolicAndBlockedUntilEdited() {
        val radFlow = MutableStateFlow(false)
        val fakeRepo = FakeOcrRepository(
            modelReady = true,
            nextOutput = OcrRecognitionOutput(
                rawLatex = """\underline{x^{4}-3x^{3}y+2x^{2}y^{2}+xy^{3}}""",
                totalMs = 2100,
                preprocessMs = 70,
                encoderMs = 500,
                decoderMs = 1530,
                nativeHeapMb = 175.0,
                jvmHeapMb = 60.0,
                polarityInverted = false,
                usesKvCache = true,
                sampleSize = 2,
                generatedTokens = 21,
            ),
        )
        val vm = SolverViewModel.createForTest(
            solverUseCase = LocalMathSolverUseCase(),
            ocrRepository = fakeRepo,
            useRadiansFlow = radFlow,
        )
        vm.updateLocale(Locale.US)

        val tempFile = File.createTempFile("ocr_case1_", ".jpg").apply { writeBytes(byteArrayOf(1)) }
        vm.registerPendingCameraCapture(tempFile)
        vm.onCameraCaptureResult(success = true)

        val pending = vm.state.value.ocrState as? OcrUiState.PendingConfirmation
        assertNotNull("Expected PendingConfirmation for Case 1", pending)
        assertEquals("x^4 - 3 * x^3 * y + 2 * x^2 * y^2 + x * y^3", pending!!.editableExpression)
        assertTrue(pending.astValidation.ok)
        assertEquals(com.calcsuits.features.ai.domain.SolverCompatibility.SYMBOLIC_UNSUPPORTED, pending.astValidation.compatibility)
        assertFalse(pending.astValidation.isSolverCompatible)
        assertEquals(listOf("x", "y"), pending.astValidation.variables)

        // Attempting to confirm MUST NOT evaluate or lose the recognized formula
        vm.confirmOcrExpression()
        assertTrue("Symbolic unsupported formula must never be evaluated", vm.state.value.records.isEmpty())
        val stillPending = vm.state.value.ocrState as? OcrUiState.PendingConfirmation
        assertNotNull("PendingConfirmation must stay open so user can edit", stillPending)
        assertEquals("x^4 - 3 * x^3 * y + 2 * x^2 * y^2 + x * y^3", stillPending!!.editableExpression)

        // User edits into a compatible expression -> now confirmation solves cleanly
        vm.onOcrDraftEdited("x^2 - 5x + 6 = 0")
        val edited = vm.state.value.ocrState as OcrUiState.PendingConfirmation
        assertEquals(com.calcsuits.features.ai.domain.SolverCompatibility.COMPATIBLE, edited.astValidation.compatibility)
        assertTrue(edited.astValidation.isSolverCompatible)

        vm.confirmOcrExpression()
        assertEquals(OcrUiState.Idle, vm.state.value.ocrState)
        assertEquals(1, vm.state.value.records.size)
        val record = vm.state.value.records.single()
        assertTrue(record.fromOcr)
        assertFalse(record.isError)
        assertNotNull(record.graphExpression)
    }

    @Test
    fun ocrCase2SubscriptPhysicsFormulaIsPreservedBlockedAndSolvableAfterNumericSubstitution() {
        val radFlow = MutableStateFlow(false)
        val fakeRepo = FakeOcrRepository(
            modelReady = true,
            nextOutput = OcrRecognitionOutput(
                rawLatex = """d = \left(0.5v_{t}-0.5v_{p}\right)t""",
                totalMs = 1850,
                preprocessMs = 65,
                encoderMs = 490,
                decoderMs = 1295,
                nativeHeapMb = 172.0,
                jvmHeapMb = 58.0,
                polarityInverted = false,
                usesKvCache = true,
                sampleSize = 2,
                generatedTokens = 18,
            ),
        )
        val vm = SolverViewModel.createForTest(
            solverUseCase = LocalMathSolverUseCase(),
            ocrRepository = fakeRepo,
            useRadiansFlow = radFlow,
        )
        vm.updateLocale(Locale.US)

        val tempFile = File.createTempFile("ocr_case2_", ".jpg").apply { writeBytes(byteArrayOf(1)) }
        vm.registerPendingCameraCapture(tempFile)
        vm.onCameraCaptureResult(success = true)

        val pending = vm.state.value.ocrState as? OcrUiState.PendingConfirmation
        assertNotNull("Expected PendingConfirmation for Case 2", pending)
        assertEquals("d = (0.5 * v_t - 0.5 * v_p) * t", pending!!.editableExpression)
        assertTrue(pending.astValidation.ok)
        assertEquals(com.calcsuits.features.ai.domain.SolverCompatibility.SYMBOLIC_UNSUPPORTED, pending.astValidation.compatibility)
        assertEquals(listOf("d", "v_t", "v_p", "t"), pending.astValidation.variables)

        // Confirm must be blocked without crashing MathExpressionEvaluator
        vm.confirmOcrExpression()
        assertTrue(vm.state.value.records.isEmpty())
        assertTrue(vm.state.value.ocrState is OcrUiState.PendingConfirmation)

        // User substitutes numeric values for v_t=10, v_p=4, t=2 -> (0.5*10 - 0.5*4)*2 = 6
        vm.onOcrDraftEdited("(0.5 * 10 - 0.5 * 4) * 2")
        val edited = vm.state.value.ocrState as OcrUiState.PendingConfirmation
        assertEquals(com.calcsuits.features.ai.domain.SolverCompatibility.COMPATIBLE, edited.astValidation.compatibility)

        vm.confirmOcrExpression()
        assertEquals(OcrUiState.Idle, vm.state.value.ocrState)
        assertEquals(1, vm.state.value.records.size)
        val record = vm.state.value.records.single()
        assertTrue(record.fromOcr)
        assertFalse(record.isError)
        assertEquals(com.calcsuits.domain.model.UiText.DynamicString("= 6"), record.headline)
        assertNull(record.graphExpression)
    }

    @Test
    fun ocrSyntaxErrorIsBlockedUntilCorrectedByUser() {
        val radFlow = MutableStateFlow(false)
        val fakeRepo = FakeOcrRepository(
            modelReady = true,
            nextOutput = OcrRecognitionOutput(
                rawLatex = """\frac{1+}{""",
                totalMs = 1400,
                preprocessMs = 50,
                encoderMs = 450,
                decoderMs = 900,
                nativeHeapMb = 160.0,
                jvmHeapMb = 55.0,
                polarityInverted = false,
                usesKvCache = true,
                sampleSize = 1,
                generatedTokens = 6,
            ),
        )
        val vm = SolverViewModel.createForTest(
            solverUseCase = LocalMathSolverUseCase(),
            ocrRepository = fakeRepo,
            useRadiansFlow = radFlow,
        )
        vm.updateLocale(Locale.US)

        val tempFile = File.createTempFile("ocr_err_", ".jpg").apply { writeBytes(byteArrayOf(1)) }
        vm.registerPendingCameraCapture(tempFile)
        vm.onCameraCaptureResult(success = true)

        val pending = vm.state.value.ocrState as? OcrUiState.PendingConfirmation
        assertNotNull(pending)
        assertFalse(pending!!.astValidation.ok)
        assertEquals(com.calcsuits.features.ai.domain.SolverCompatibility.SYNTAX_ERROR, pending.astValidation.compatibility)

        vm.confirmOcrExpression()
        assertTrue(vm.state.value.records.isEmpty())
        assertTrue(vm.state.value.ocrState is OcrUiState.PendingConfirmation)

        vm.onOcrDraftEdited("(1 + 3) / 2")
        vm.confirmOcrExpression()
        assertEquals(OcrUiState.Idle, vm.state.value.ocrState)
        assertEquals(1, vm.state.value.records.size)
        assertEquals(com.calcsuits.domain.model.UiText.DynamicString("= 2"), vm.state.value.records.single().headline)
    }

    @Test
    fun directSolverQueryHandlesValidSymbolicFormulasGracefullyWithoutEvaluatorError() {
        val radFlow = MutableStateFlow(false)
        val vm = SolverViewModel.createForTest(
            solverUseCase = LocalMathSolverUseCase(),
            ocrRepository = FakeOcrRepository(modelReady = false),
            useRadiansFlow = radFlow,
        )
        vm.updateLocale(Locale.US)

        vm.solveQuery("""\underline{x^{4}-3x^{3}y+2x^{2}y^{2}+xy^{3}}""")
        val case1Rec = vm.state.value.records.last()
        assertFalse("Valid symbolic formula must not be flagged as syntax/eval error", case1Rec.isError)
        assertEquals("x^4 - 3 * x^3 * y + 2 * x^2 * y^2 + x * y^3", case1Rec.normalizedExpression)
        assertNull(case1Rec.graphExpression)
        assertEquals(
            com.calcsuits.domain.model.UiText.StringResource(com.calcsuits.R.string.solver_symbolic_unsupported_headline),
            case1Rec.headline,
        )

        vm.solveQuery("""d = \left(0.5v_{t}-0.5v_{p}\right)t""")
        val case2Rec = vm.state.value.records.last()
        assertFalse(case2Rec.isError)
        assertEquals("d = (0.5 * v_t - 0.5 * v_p) * t", case2Rec.normalizedExpression)
        assertNull(case2Rec.graphExpression)
        assertEquals(
            com.calcsuits.domain.model.UiText.StringResource(com.calcsuits.R.string.solver_symbolic_unsupported_headline),
            case2Rec.headline,
        )

        vm.solveQuery("2x^2 + 3y = 0")
        val multiVarEqRec = vm.state.value.records.last()
        assertFalse(multiVarEqRec.isError)
        assertNull(multiVarEqRec.graphExpression)
        assertEquals(
            com.calcsuits.domain.model.UiText.StringResource(com.calcsuits.R.string.solver_symbolic_unsupported_headline),
            multiVarEqRec.headline,
        )

        // Genuine syntax error still produces isError = true
        vm.solveQuery("2 + * 3")
        val badRec = vm.state.value.records.last()
        assertTrue(badRec.isError)
    }

    @Test
    fun incompatibleSemanticAndAmbiguousOcrOutputsNeverReachNumericEvaluator() {
        val blockedInputs = listOf(
            """\boxed{x+y}""",
            """\operatorname{sen}(x)""",
            """\text{m}""",
            """\mbox{kg}""",
            """\boldsymbol{v}""",
            """xy""",
            """x^2y""",
            """xy^3""",
            """abc""",
            """min""",
            """\overline{x}""",
            """\bar{x}""",
            """\hat{u}""",
            """\vec{v}""",
        )

        for (rawLatex in blockedInputs) {
            val radFlow = MutableStateFlow(false)
            val fakeRepo = FakeOcrRepository(
                modelReady = true,
                nextOutput = OcrRecognitionOutput(
                    rawLatex = rawLatex,
                    totalMs = 1500,
                    preprocessMs = 50,
                    encoderMs = 450,
                    decoderMs = 1000,
                    nativeHeapMb = 165.0,
                    jvmHeapMb = 55.0,
                    polarityInverted = false,
                    usesKvCache = true,
                    sampleSize = 1,
                    generatedTokens = 8,
                ),
            )
            val vm = SolverViewModel.createForTest(
                solverUseCase = LocalMathSolverUseCase(),
                ocrRepository = fakeRepo,
                useRadiansFlow = radFlow,
            )
            vm.updateLocale(Locale.US)

            val tempFile = File.createTempFile("ocr_block_", ".jpg").apply { writeBytes(byteArrayOf(1)) }
            vm.registerPendingCameraCapture(tempFile)
            vm.onCameraCaptureResult(success = true)

            val pending = vm.state.value.ocrState as? OcrUiState.PendingConfirmation
            assertNotNull("Expected PendingConfirmation for '$rawLatex'", pending)
            assertFalse(
                "Expression '$rawLatex' must NOT be solver-compatible",
                pending!!.astValidation.isSolverCompatible,
            )

            vm.confirmOcrExpression()
            assertTrue(
                "Expression '$rawLatex' must never reach numeric evaluator or create a record",
                vm.state.value.records.isEmpty(),
            )
            assertTrue(
                "PendingConfirmation must remain editable for '$rawLatex'",
                vm.state.value.ocrState is OcrUiState.PendingConfirmation,
            )
        }

        // User can edit \operatorname{sen}(x) to sin(30) and evaluate cleanly
        val radFlow = MutableStateFlow(false)
        val fakeRepo = FakeOcrRepository(
            modelReady = true,
            nextOutput = OcrRecognitionOutput(
                rawLatex = """\operatorname{sen}(x)""",
                totalMs = 1500,
                preprocessMs = 50,
                encoderMs = 450,
                decoderMs = 1000,
                nativeHeapMb = 165.0,
                jvmHeapMb = 55.0,
                polarityInverted = false,
                usesKvCache = true,
                sampleSize = 1,
                generatedTokens = 8,
            ),
        )
        val vm = SolverViewModel.createForTest(
            solverUseCase = LocalMathSolverUseCase(),
            ocrRepository = fakeRepo,
            useRadiansFlow = radFlow,
        )
        vm.updateLocale(Locale.US)
        val tempFile = File.createTempFile("ocr_sen_edit_", ".jpg").apply { writeBytes(byteArrayOf(1)) }
        vm.registerPendingCameraCapture(tempFile)
        vm.onCameraCaptureResult(success = true)
        vm.onOcrDraftEdited("sin(30)")
        vm.confirmOcrExpression()
        assertEquals(OcrUiState.Idle, vm.state.value.ocrState)
        assertEquals(1, vm.state.value.records.size)
        assertEquals(com.calcsuits.domain.model.UiText.DynamicString("= 0.5"), vm.state.value.records.single().headline)
    }
}
