package com.bhaskar.tangle.presentation.clusterexplain

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bhaskar.tangle.domain.model.DecisionMethod

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClusterExplainSheet(
    state: ClusterExplainState,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    ModalBottomSheet(onDismissRequest = onDismiss, modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Text(
                text = "Why this cluster?",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(16.dp))

            if (state.isLoading) {
                CircularProgressIndicator()
            } else {
                val explanation = state.explanation
                if (explanation == null) {
                    Text("No explanation available for this item.")
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Decision Method:", fontWeight = FontWeight.SemiBold)
                        Text(
                            text = explanation.decisionMethod.name,
                            color = when (explanation.decisionMethod) {
                                DecisionMethod.DETERMINISTIC_SIMILARITY -> MaterialTheme.colorScheme.primary
                                DecisionMethod.AGENT_JUDGMENT -> MaterialTheme.colorScheme.secondary
                                DecisionMethod.USER_MANUAL -> MaterialTheme.colorScheme.error
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    if (explanation.similarityScore != null) {
                        Text("Similarity Score: ${(explanation.similarityScore * 100).toInt()}%")
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    
                    if (explanation.matchedSignals.isNotEmpty()) {
                        Text("Matched Signals:", fontWeight = FontWeight.SemiBold)
                        Spacer(modifier = Modifier.height(4.dp))
                        explanation.matchedSignals.forEach { signal ->
                            Text("• ${signal.label}: ${signal.detail}", style = MaterialTheme.typography.bodyMedium)
                        }
                    } else {
                        Text("No specific signals recorded.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}
