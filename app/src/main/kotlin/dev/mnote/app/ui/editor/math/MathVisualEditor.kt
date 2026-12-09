@file:Suppress(
    "CyclomaticComplexMethod",
    "LongMethod",
    "LongParameterList",
    "MagicNumber",
    "TooManyFunctions"
)

package dev.mnote.app.ui.editor.math

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hrm.latex.renderer.EditorRenderInfo
import com.hrm.latex.renderer.LatexEditorCanvas
import com.hrm.latex.renderer.editor.CursorCalculator
import com.hrm.latex.renderer.editor.EditorState
import com.hrm.latex.renderer.model.LatexConfig
import dev.mnote.app.R
import kotlinx.coroutines.delay

/**
 * Native visual formula canvas.
 *
 * A hidden BasicTextField owns the platform keyboard/IME. The visible canvas
 * renders the parsed LaTeX and maps taps back to source offsets through the
 * renderer layout map.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun MathVisualEditor(
    editorState: EditorState,
    config: LatexConfig,
    modifier: Modifier = Modifier,
    maxCanvasHeight: Dp = 260.dp,
    onStateChange: (text: String, cursor: Int) -> Unit,
    onShowSource: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val cursorColor = MaterialTheme.colorScheme.primary
    val outlineColor = MaterialTheme.colorScheme.outlineVariant
    val hintColor = MaterialTheme.colorScheme.onSurfaceVariant
    val currentOnStateChange by rememberUpdatedState(onStateChange)
    val placeholder = stringResource(R.string.math_editor_placeholder)
    val keyboardLabel = stringResource(R.string.math_editor_keyboard)
    val backspaceLabel = stringResource(R.string.math_editor_backspace)
    val nextSlotLabel = stringResource(R.string.math_editor_next_slot)
    val parseWarning = stringResource(R.string.math_editor_parse_warning)
    val sourceAction = stringResource(R.string.math_editor_open_source)
    val slotHint = stringResource(R.string.math_editor_slot_hint)
    val inputLabel = stringResource(R.string.math_editor_input)

    var renderInfo by remember { mutableStateOf<EditorRenderInfo?>(null) }
    var isFocused by remember { mutableStateOf(false) }
    var cursorVisible by remember { mutableStateOf(false) }
    var textFieldValue by remember {
        mutableStateOf(
            TextFieldValue(
                text = editorState.text,
                selection = TextRange(editorState.cursorOffset)
            )
        )
    }
    val horizontalScroll = rememberScrollState()
    val verticalScroll = rememberScrollState()

    LaunchedEffect(editorState.text, editorState.cursorOffset) {
        currentOnStateChange(editorState.text, editorState.cursorOffset)
        val desired = TextFieldValue(
            text = editorState.text,
            selection = TextRange(editorState.cursorOffset)
        )
        if (textFieldValue.text != desired.text ||
            textFieldValue.selection != desired.selection
        ) {
            textFieldValue = desired
        }
    }

    LaunchedEffect(editorState.cursorOffset, editorState.text) {
        cursorVisible = true
        while (true) {
            delay(530)
            cursorVisible = !cursorVisible
        }
    }

    fun requestKeyboard() {
        focusRequester.requestFocus()
        keyboardController?.show()
    }

    fun navigateToNextSlot(): Boolean {
        val next = MathSlotNavigator.nextSlotOffset(
            editorState.cursorOffset,
            editorState.document
        ) ?: return false
        editorState.moveCursorTo(next)
        return true
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        EditorControlRow(
            keyboardLabel = keyboardLabel,
            backspaceLabel = backspaceLabel,
            nextSlotLabel = nextSlotLabel,
            slotHint = slotHint,
            onKeyboard = ::requestKeyboard,
            onBackspace = editorState::backspace,
            onNextSlot = { navigateToNextSlot() }
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 112.dp, max = maxCanvasHeight)
                .background(Color.White, RoundedCornerShape(12.dp))
                .border(
                    width = 1.dp,
                    color = if (isFocused) MaterialTheme.colorScheme.primary else outlineColor,
                    shape = RoundedCornerShape(12.dp)
                )
                .padding(10.dp)
        ) {
            if (editorState.text.isBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures {
                                editorState.moveCursorTo(0)
                                requestKeyboard()
                            }
                        },
                    contentAlignment = androidx.compose.ui.Alignment.Center
                ) {
                    Text(
                        text = placeholder,
                        color = hintColor,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .horizontalScroll(horizontalScroll)
                        .verticalScroll(verticalScroll)
                ) {
                    Box(
                        modifier = Modifier
                            .testTag("math-canvas")
                            .pointerInput(editorState.text) {
                                detectTapGestures { offset ->
                                    val info = renderInfo ?: return@detectTapGestures
                                    val newOffset = CursorCalculator.hitTestToOffset(
                                        px = offset.x,
                                        py = offset.y,
                                        layoutMap = editorState.layoutMap,
                                        horizontalPadding = info.horizontalPadding,
                                        verticalPadding = info.verticalPadding,
                                        textLength = editorState.text.length
                                    )
                                    editorState.moveCursorTo(newOffset)
                                    requestKeyboard()
                                }
                            }
                    ) {
                        LatexEditorCanvas(
                            children = editorState.document.children,
                            config = config,
                            isDarkTheme = false,
                            layoutMap = editorState.layoutMap,
                            onRenderInfoChanged = { renderInfo = it },
                            overlay = {
                                val info = renderInfo ?: return@LatexEditorCanvas
                                if (!cursorVisible) return@LatexEditorCanvas
                                val position = CursorCalculator.calculate(
                                    cursorOffset = editorState.cursorOffset,
                                    layoutMap = editorState.layoutMap,
                                    horizontalPadding = info.horizontalPadding,
                                    verticalPadding = info.verticalPadding
                                ) ?: return@LatexEditorCanvas
                                drawLine(
                                    color = cursorColor,
                                    start = Offset(position.x, position.y),
                                    end = Offset(position.x, position.y + position.height),
                                    strokeWidth = 1.5.dp.toPx()
                                )
                            }
                        )
                    }
                }
            }

            BasicTextField(
                value = textFieldValue,
                onValueChange = { value ->
                    val newText = value.text
                    val oldText = textFieldValue.text
                    if (newText != oldText) {
                        val enterInsert = newText.length == oldText.length + 1 &&
                            newText.contains('\n') &&
                            !oldText.contains('\n')
                        if (enterInsert && navigateToNextSlot()) {
                            textFieldValue = TextFieldValue(
                                text = editorState.text,
                                selection = TextRange(editorState.cursorOffset)
                            )
                            return@BasicTextField
                        }
                        val filtered = newText.replace("\n", "")
                        if (filtered != editorState.text) {
                            editorState.updateText(filtered)
                            editorState.moveCursorTo(
                                value.selection.start.coerceIn(0, filtered.length)
                            )
                        }
                    }
                    val cursor = value.selection.start
                    if (cursor != editorState.cursorOffset) {
                        editorState.moveCursorTo(cursor)
                    }
                    textFieldValue = TextFieldValue(
                        text = editorState.text,
                        selection = TextRange(editorState.cursorOffset)
                    )
                },
                modifier = Modifier
                    .focusRequester(focusRequester)
                    .onFocusChanged { focusState -> isFocused = focusState.isFocused }
                    .size(1.dp)
                    .alpha(0.01f)
                    .testTag("math-input")
                    .semantics {
                        contentDescription = inputLabel
                    },
                textStyle = TextStyle(
                    color = Color.Transparent,
                    fontSize = 1.sp,
                    fontFamily = FontFamily.Monospace
                ),
                cursorBrush = SolidColor(Color.Transparent),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Next
                ),
                keyboardActions = KeyboardActions(
                    onNext = {
                        if (!navigateToNextSlot()) {
                            keyboardController?.hide()
                        }
                    }
                ),
                singleLine = false
            )
        }

        if (!editorState.parseSuccess && editorState.text.isNotBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = parseWarning,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.widthIn(max = 320.dp)
                )
                TextButton(onClick = onShowSource) {
                    Text(sourceAction)
                }
            }
        }
    }
}

@Composable
private fun EditorControlRow(
    keyboardLabel: String,
    backspaceLabel: String,
    nextSlotLabel: String,
    slotHint: String,
    onKeyboard: () -> Unit,
    onBackspace: () -> Unit,
    onNextSlot: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        TextButton(onClick = onKeyboard) {
            Text(
                text = "⌨",
                modifier = Modifier.semantics {
                    contentDescription = keyboardLabel
                }
            )
        }
        TextButton(onClick = onBackspace) {
            Text(
                text = "⌫",
                modifier = Modifier.semantics {
                    contentDescription = backspaceLabel
                }
            )
        }
        TextButton(onClick = onNextSlot) {
            Text(
                text = "⇥",
                modifier = Modifier.semantics {
                    contentDescription = nextSlotLabel
                }
            )
        }
        Text(
            text = slotHint,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.align(androidx.compose.ui.Alignment.CenterVertically)
        )
    }
}
