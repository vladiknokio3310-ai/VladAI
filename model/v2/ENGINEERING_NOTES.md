# VladAI v2 engineering notes

## Runtime parity fixes

- Android RMSNorm now follows the exact training operation: multiply by the reciprocal
  square root of the mean squared activation and the learned scale. It does not subtract
  the mean.
- Android BPE encoding now permits merges whose left or right operand is itself a merged
  token. This is required for multi-level BPE vocabularies.
- The Android generation prefix matches the training examples: `Ты: вопрос\nVladAI:`.
- Unknown ordinary chat questions can reach the local v2 runtime after saved knowledge
  and small-talk handling. Explicit slash commands remain separate.

These changes improve consistency between the Python trainer and Android runtime.
They do not guarantee high response quality; that depends on corpus scale and training.
