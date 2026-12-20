package uz.ustahisob

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import uz.ustahisob.ui.AppNavigation
import uz.ustahisob.ui.theme.UstaHisobTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { UstaHisobTheme { AppNavigation() } }
    }
}
