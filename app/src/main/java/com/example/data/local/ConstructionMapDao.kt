package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ConstructionMapDao {
    // Saltillo zones (Offline Map cache)
    @Query("SELECT * FROM saltillo_zones ORDER BY isForeign ASC, name ASC")
    fun observeZones(): Flow<List<SaltilloZoneEntity>>

    @Query("SELECT COUNT(*) FROM saltillo_zones")
    suspend fun countZones(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertZones(zones: List<SaltilloZoneEntity>)

    // Protected Tabulador
    @Query("SELECT * FROM tabulador_items ORDER BY isArchitectConcept ASC, tradeName ASC, concept ASC")
    fun observeTabulador(): Flow<List<TabuladorEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTabuladorItems(items: List<TabuladorEntity>)

    // Contractors & Specialists (Offline Contact & Profile directory)
    @Query("SELECT * FROM contractors ORDER BY quarantined ASC, rating DESC")
    fun observeContractors(): Flow<List<ContractorEntity>>

    @Query("SELECT * FROM contractors WHERE id = :id")
    suspend fun getContractorById(id: String): ContractorEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertContractors(items: List<ContractorEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertContractor(item: ContractorEntity)

    @Query("UPDATE contractors SET syncStateName = 'SYNCED' WHERE syncStateName != 'SYNCED'")
    suspend fun markAllContractorsSynced()

    // Active Projects
    @Query("SELECT * FROM projects ORDER BY createdAtMillis DESC")
    fun observeProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :id")
    suspend fun getProjectById(id: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProjects(items: List<ProjectEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(item: ProjectEntity)

    @Query("UPDATE projects SET syncStateName = 'SYNCED' WHERE syncStateName != 'SYNCED'")
    suspend fun markAllProjectsSynced()

    // Offline Client Contacts
    @Query("SELECT * FROM client_contacts ORDER BY name ASC")
    fun observeClientContacts(): Flow<List<ClientContactEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertClientContacts(items: List<ClientContactEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertClientContact(item: ClientContactEntity)

    // Sync Queue (Outbox)
    @Query("SELECT * FROM sync_queue WHERE status != 'SYNCED' ORDER BY createdAtMillis DESC")
    fun observePendingSyncQueue(): Flow<List<SyncQueueEntity>>

    @Query("SELECT * FROM sync_queue ORDER BY createdAtMillis DESC LIMIT 25")
    fun observeAllSyncQueue(): Flow<List<SyncQueueEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueueSync(item: SyncQueueEntity)

    @Query("UPDATE sync_queue SET status = 'SYNCED' WHERE status != 'SYNCED'")
    suspend fun markQueueSynced()

    @Query("DELETE FROM sync_queue WHERE status = 'SYNCED'")
    suspend fun clearSyncedQueue()

    // App Metadata
    @Query("SELECT * FROM app_meta")
    fun observeMeta(): Flow<List<AppMetaEntity>>

    @Query("SELECT value FROM app_meta WHERE `key` = :key LIMIT 1")
    suspend fun getMetaValue(key: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMeta(meta: AppMetaEntity)

    // Push Alerts History (Offline-First)
    @Query("SELECT * FROM push_alerts ORDER BY createdAtMillis DESC LIMIT 60")
    fun observeAlerts(): Flow<List<PushAlertEntity>>

    @Query("SELECT COUNT(*) FROM push_alerts")
    suspend fun countAlerts(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAlert(alert: PushAlertEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAlerts(alerts: List<PushAlertEntity>)

    @Query("UPDATE push_alerts SET isRead = 1 WHERE id = :id")
    suspend fun markAlertRead(id: String)

    @Query("UPDATE push_alerts SET isRead = 1 WHERE isRead = 0")
    suspend fun markAllAlertsRead()

    @Query("UPDATE push_alerts SET syncStateName = 'SYNCED' WHERE syncStateName != 'SYNCED'")
    suspend fun markAllAlertsSynced()

    @Query("DELETE FROM push_alerts")
    suspend fun clearAlerts()

    // User Media Posts (Photos, Videos, Reels)
    @Query("SELECT * FROM user_posts ORDER BY createdAtMillis DESC")
    fun observeUserPosts(): Flow<List<UserPostEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUserPost(post: UserPostEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUserPosts(posts: List<UserPostEntity>)

    @Query("DELETE FROM user_posts WHERE id = :id")
    suspend fun deleteUserPost(id: String)
}
