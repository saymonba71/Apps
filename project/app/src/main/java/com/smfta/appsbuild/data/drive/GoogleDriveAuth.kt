package com.smfta.appsbuild.data.drive

import android.content.Context
import android.accounts.Account
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.Scope

object GoogleDriveAuth {
    const val DRIVE_SCOPE_FILE = "https://www.googleapis.com/auth/drive.file"
    const val DRIVE_SCOPE_APPDATA = "https://www.googleapis.com/auth/drive.appdata"
    private const val TOKEN_SCOPE = "oauth2:$DRIVE_SCOPE_FILE $DRIVE_SCOPE_APPDATA"

    fun signInOptions(context: Context): GoogleSignInOptions = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
        .requestEmail()
        .requestScopes(Scope(DRIVE_SCOPE_FILE), Scope(DRIVE_SCOPE_APPDATA))
        .build()

    fun getFreshAccessToken(context: Context): String {
        val account = GoogleSignIn.getLastSignedInAccount(context)
            ?: error("Google Drive is not connected. Connect your Google account in Settings.")
        val androidAccount: Account = account.account ?: error("Google account is missing an Android account handle.")
        return GoogleAuthUtil.getToken(context, androidAccount, TOKEN_SCOPE)
    }

    fun clear(context: Context) {
        GoogleSignIn.getClient(context, signInOptions(context)).signOut()
    }
}
