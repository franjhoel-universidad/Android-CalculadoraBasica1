package com.example.calculadoracompose

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    CalculatorScreen()
                }
            }
        }
    }
}

private enum class Operation { ADD, SUBTRACT, MULTIPLY, DIVIDE }

@Composable
private fun CalculatorScreen() {
    val mc = remember { MathContext(16, RoundingMode.HALF_UP) }

    data class CalcState(
        val display: String = "0",
        val pendingOp: Operation? = null,
        val accumulator: BigDecimal? = null,
        val clearOnNext: Boolean = false,
        val error: String? = null // cuando es no-nulo, la calculadora está en estado de error
    )

    var state by remember { mutableStateOf(CalcState()) }

    fun toBD(s: String): BigDecimal = s.toBigDecimalOrNull() ?: BigDecimal.ZERO

    fun fmt(bd: BigDecimal): String {
        val s = bd.stripTrailingZeros().toPlainString()
        return if (s == "-0") "0" else s
    }

    fun opSymbol(op: Operation): String = when (op) {
        Operation.ADD -> "+"
        Operation.SUBTRACT -> "−"
        Operation.MULTIPLY -> "×"
        Operation.DIVIDE -> "÷"
    }

    fun applyOp(a: BigDecimal, b: BigDecimal, op: Operation): BigDecimal = when (op) {
        Operation.ADD -> a.add(b, mc)
        Operation.SUBTRACT -> a.subtract(b, mc)
        Operation.MULTIPLY -> a.multiply(b, mc)
        Operation.DIVIDE -> {
            if (b.compareTo(BigDecimal.ZERO) == 0) throw ArithmeticException("División por cero")
            a.divide(b, 12, RoundingMode.HALF_UP)
        }
    }

    fun expressionText(s: CalcState): String {
        // Muestra la expresión que se está construyendo
        if (s.error != null) return s.error
        val acc = s.accumulator
        val pending = s.pendingOp
        return when {
            acc == null && pending == null -> s.display
            acc != null && pending != null && s.clearOnNext -> "${fmt(acc)} ${opSymbol(pending)}"
            acc != null && pending != null -> "${fmt(acc)} ${opSymbol(pending)} ${s.display}"
            else -> s.display
        }
    }

    fun setError(message: String) {
        state = state.copy(
            display = "Error",
            error = message,
            // Mantener accumulator/pending por si se quiere inspeccionar, pero bloquear entradas hasta limpiar
            clearOnNext = true
        )
    }

    fun resetIfError() {
        if (state.error != null) state = CalcState()
    }

    fun onDigit(d: Char) {
        if (state.error != null) {
            // Reinicia desde cero si estaba en error
            state = CalcState(display = d.toString())
            return
        }
        state = if (state.clearOnNext) {
            state.copy(display = d.toString(), clearOnNext = false)
        } else {
            val newDisplay = if (state.display == "0") d.toString() else state.display + d
            state.copy(display = newDisplay)
        }
    }

    fun onDecimal() {
        if (state.error != null) {
            state = CalcState(display = "0.")
            return
        }
        if (state.clearOnNext) {
            state = state.copy(display = "0.", clearOnNext = false)
        } else if (!state.display.contains(".")) {
            state = state.copy(display = state.display + ".")
        }
    }

    fun onClearAll() {
        state = CalcState()
    }

    fun onDelete() {
        if (state.error != null || state.clearOnNext) return
        val s = state.display
        state = when {
            s.length > 1 -> state.copy(display = s.dropLast(1))
            else -> state.copy(display = "0")
        }
    }

    fun onPercent() {
        if (state.error != null) return
        val value = toBD(state.display)
        val result = value.divide(BigDecimal(100), 12, RoundingMode.HALF_UP)
        state = state.copy(display = fmt(result))
    }

    fun onOperation(op: Operation) {
        if (state.error != null) return
        val current = toBD(state.display)
        val acc = state.accumulator
        val pending = state.pendingOp
        val newAcc = try {
            when {
                acc == null -> current
                pending == null -> current
                state.clearOnNext -> acc // si recién cambiaste de operación, no recalcular
                else -> applyOp(acc, current, pending)
            }
        } catch (e: ArithmeticException) {
            setError("Error división por cero")
            return
        }
        state = state.copy(
            accumulator = newAcc,
            pendingOp = op,
            clearOnNext = true,
            display = if (acc == null) state.display else fmt(newAcc),
            error = null
        )
    }

    fun onEquals() {
        if (state.error != null) return
        val acc = state.accumulator
        val pending = state.pendingOp
        if (acc != null && pending != null) {
            val current = toBD(state.display)
            val result = try {
                applyOp(acc, current, pending)
            } catch (e: ArithmeticException) {
                setError("Error división por cero")
                return
            }
            state = state.copy(
                display = fmt(result),
                accumulator = null,
                pendingOp = null,
                clearOnNext = true,
                error = null
            )
        }
    }

    CalculatorUI(
        display = state.display,
        expression = expressionText(state),
        isError = state.error != null,
        onDigit = ::onDigit,
        onDecimal = ::onDecimal,
        onClearAll = ::onClearAll,
        onDelete = ::onDelete,
        onPercent = ::onPercent,
        onOpAdd = { onOperation(Operation.ADD) },
        onOpSub = { onOperation(Operation.SUBTRACT) },
        onOpMul = { onOperation(Operation.MULTIPLY) },
        onOpDiv = { onOperation(Operation.DIVIDE) },
        onEquals = ::onEquals
    )
}

@Composable
private fun CalculatorUI(
    display: String,
    expression: String,
    isError: Boolean,
    onDigit: (Char) -> Unit,
    onDecimal: () -> Unit,
    onClearAll: () -> Unit,
    onDelete: () -> Unit,
    onPercent: () -> Unit,
    onOpAdd: () -> Unit,
    onOpSub: () -> Unit,
    onOpMul: () -> Unit,
    onOpDiv: () -> Unit,
    onEquals: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {
        // Área de display
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.BottomEnd
        ) {
            Column(horizontalAlignment = Alignment.End) {
                // Expresión en construcción o mensaje de error
                Text(
                    text = expression,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.End,
                    lineHeight = 22.sp,
                    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
                Spacer(Modifier.height(2.dp))
                // Número principal / resultado
                Text(
                    text = display,
                    fontSize = 48.sp,
                    fontWeight = FontWeight.Light,
                    textAlign = TextAlign.End,
                    lineHeight = 52.sp
                )
            }
        }

        // Teclado
        val padModifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)

        Column(
            modifier = padModifier,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                CalcButton("AC", Modifier.weight(1f), onClearAll)
                CalcButton("⌫",  Modifier.weight(1f), onDelete)
                CalcButton("%",  Modifier.weight(1f), onPercent)
                CalcButton("÷",  Modifier.weight(1f), onOpDiv)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                CalcButton("7", Modifier.weight(1f)) { onDigit('7') }
                CalcButton("8", Modifier.weight(1f)) { onDigit('8') }
                CalcButton("9", Modifier.weight(1f)) { onDigit('9') }
                CalcButton("×", Modifier.weight(1f), onOpMul)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                CalcButton("4", Modifier.weight(1f)) { onDigit('4') }
                CalcButton("5", Modifier.weight(1f)) { onDigit('5') }
                CalcButton("6", Modifier.weight(1f)) { onDigit('6') }
                CalcButton("−", Modifier.weight(1f), onOpSub)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                CalcButton("1", Modifier.weight(1f)) { onDigit('1') }
                CalcButton("2", Modifier.weight(1f)) { onDigit('2') }
                CalcButton("3", Modifier.weight(1f)) { onDigit('3') }
                CalcButton("+", Modifier.weight(1f), onOpAdd)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                // "0" ancho doble
                CalcButton("0", Modifier.weight(2f)) { onDigit('0') }
                CalcButton(".", Modifier.weight(1f), onDecimal)
                CalcButton("=", Modifier.weight(1f), onEquals)
            }
        }
    }
}

@Composable
private fun CalcButton(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        modifier = modifier.height(64.dp)
    ) {
        Text(label, fontSize = 22.sp)
    }
}
