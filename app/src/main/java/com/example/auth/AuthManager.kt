package com.example.auth

import android.content.Context
import com.google.firebase.FirebaseApp

fun isFirebaseConfigured(context: Context): Boolean = runCatching {
    val appCtx = context.applicationContext ?: context
    FirebaseApp.getApps(appCtx).isNotEmpty() || FirebaseApp.initializeApp(appCtx) != null
}.getOrDefault(false)
