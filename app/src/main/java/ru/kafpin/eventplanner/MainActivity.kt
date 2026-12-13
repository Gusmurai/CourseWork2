package ru.kafpin.eventplanner

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.navigation.fragment.NavHostFragment
import ru.kafpin.eventplanner.data.local.TokenManager
import ru.kafpin.eventplanner.push.EventMessagingService

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        EventMessagingService.createChannel(this)

        val tokenManager = TokenManager(this)
        val navHostFragment = supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        val navController = navHostFragment.navController

        val loggedIn = tokenManager.isLoggedIn()
        val destination = navController.currentDestination?.id
        val needsSignIn = !loggedIn && destination != null &&
            destination != R.id.loginFragment && destination != R.id.registerFragment
        if ((savedInstanceState == null && loggedIn) || needsSignIn) {
            val navGraph = navController.navInflater.inflate(R.navigation.nav_graph)
            navGraph.setStartDestination(when {
                !loggedIn -> R.id.loginFragment
                tokenManager.getUserRole() == "ROLE_ADMIN" -> R.id.adminFragment
                else -> R.id.eventListFragment
            })
            navController.graph = navGraph
        }
    }
}
