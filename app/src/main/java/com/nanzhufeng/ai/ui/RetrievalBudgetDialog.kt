package com.nanzhufeng.ai.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nanzhufeng.ai.domain.RetrievalBudget

@Composable
internal fun RetrievalBudgetDialog(
    previous: RetrievalBudget?,
    initialGrant: Long = 0,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
) {
    var text by remember { mutableStateOf(if (initialGrant>0) RetrievalBudget.money(initialGrant).drop(1) else "") }
    val grant = if (text.isBlank() && (previous==null || previous.canSearch())) 0L else RetrievalBudget.parse(text)
    val next = grant?.takeIf { it <= RetrievalBudget.MAX_GRANT - (previous?.granted ?: 0) }
        ?.let { previous?.copy(granted=previous.granted+it) ?: RetrievalBudget("",it) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (previous==null) "附件检索预算" else "继续检索", Modifier.fillMaxWidth(), textAlign=TextAlign.Center) },
        text = {
            Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
                previous?.let { Text(it.summary()) }
                Text(if (previous==null) "只用于本次附件检索，可留空。预算不足时停止新增检索，由原模型结合附件和已有资料回答。"
                    else "只查剩余事项。非实时结果长期保留。已查部分不再发送。")
                OutlinedTextField(
                    value=text, onValueChange={text=it}, singleLine=true, shape=RoundedCornerShape(50),
                    placeholder={ Text(if (previous==null) "预算金额（元）" else if (previous.canSearch()) "追加金额（可留空）" else "追加金额（元）") },
                    keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal), modifier=Modifier.fillMaxWidth()
                )
                if (text.isNotBlank() && next==null) Text("请输入正数，最多两位小数。")
                else if (previous!=null && next!=null && !next.canSearch()) Text("余额不足以预留下一批费用，请调整追加金额。")
                else if (previous!=null && next!=null && grant!=0L) Text("追加后预算 ${RetrievalBudget.money(next.granted)}")
                Text("按服务实报控制下一批，单批实收可能超出预算。识读、清点和最终回答另计。", style=MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton={ TextButton(enabled=next?.canSearch()==true,onClick={ grant?.let(onConfirm) }) {
            Text(if (previous==null) (if (grant==0L) "不设预算" else "保存") else if (grant==0L) "继续检索" else "追加并续查")
        } },
        dismissButton={ TextButton(onClick=onDismiss) { Text("取消") } },
    )
}
