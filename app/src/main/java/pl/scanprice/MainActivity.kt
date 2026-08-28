package pl.scanprice

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import pl.scanprice.ui.ScanScreen
import pl.scanprice.ui.theme.ScanPriceTheme

class MainActivity : ComponentActivity() {
    private val viewModel: ScanViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ScanPriceTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    ScanScreen(viewModel)
                }
            }
        }
    }
}
