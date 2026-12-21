package io.github.lee.kmp.apps.brick

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import io.github.lee.kmp.apps.brick.di.brickModules
import org.koin.compose.KoinApplication

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            App()
        }
    }
}

/**
 * 预览没有 `Application.onCreate`，容器不会自己起来，所以在外面补一个：
 * [KoinApplication] 只在这个预览进程里 startKoin，真机上永远走 BrickApplication。
 */
@Preview
@Composable
fun AppAndroidPreview() {
    KoinApplication(application = { modules(brickModules) }) {
        App()
    }
}
