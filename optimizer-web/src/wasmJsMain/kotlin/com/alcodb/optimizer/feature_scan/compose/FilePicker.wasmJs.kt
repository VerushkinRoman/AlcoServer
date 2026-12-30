package com.alcodb.optimizer.feature_scan.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.alcodb.optimizer.feature_scan.domain.models.BackupFile
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.JsFun

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun(
    """
    (cb) => {
      const input = document.createElement('input');
      input.type = 'file';
      input.accept = '.db';
      input.style.display = 'none';
      document.body.appendChild(input);
      input.onchange = () => {
        const file = input.files && input.files[0];
        if (!file) {
          document.body.removeChild(input);
          cb('', '');
          return;
        }
        const reader = new FileReader();
        reader.onload = () => {
          const result = String(reader.result || '');
          const base64 = result.split(',')[1] || '';
          document.body.removeChild(input);
          cb(file.name, base64);
        };
        reader.onerror = () => {
          document.body.removeChild(input);
          cb('', '');
        };
        reader.readAsDataURL(file);
      };
      input.click();
    }
    """,
)
private external fun pickFileJs(cb: (String, String) -> Unit)

@OptIn(ExperimentalEncodingApi::class)
@Composable
actual fun rememberBackupFilePickerLauncher(onResult: (BackupFile?) -> Unit): () -> Unit {
    return remember(onResult) {
        {
            pickFileJs { name, base64 ->
                if (name.isEmpty()) {
                    onResult(null)
                } else {
                    val bytes = runCatching { Base64.Default.decode(base64) }.getOrDefault(ByteArray(0))
                    onResult(BackupFile(name, bytes))
                }
            }
        }
    }
}
