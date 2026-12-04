package com.example.di

import android.content.Context
import androidx.room.Room
import com.example.R
import com.example.data.local.BeiDao
import com.example.data.local.BeiDatabase
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideBeiDatabase(@ApplicationContext context: Context): BeiDatabase =
        Room.databaseBuilder(
            context,
            BeiDatabase::class.java,
            "bei_class_register.db"
        ).fallbackToDestructiveMigration(false).build()

    @Provides
    fun provideBeiDao(db: BeiDatabase): BeiDao = db.beiDao()

    @Provides
    @Singleton
    fun provideFirebaseAuth(): FirebaseAuth = Firebase.auth

    @Provides
    @Singleton
    fun provideFirebaseFirestore(@ApplicationContext context: Context): FirebaseFirestore =
        FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
}
