package com.aisandbox.data.db;

import androidx.annotation.NonNull;
import androidx.room.DatabaseConfiguration;
import androidx.room.InvalidationTracker;
import androidx.room.RoomDatabase;
import androidx.room.RoomOpenHelper;
import androidx.room.migration.AutoMigrationSpec;
import androidx.room.migration.Migration;
import androidx.room.util.DBUtil;
import androidx.room.util.TableInfo;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.sqlite.db.SupportSQLiteOpenHelper;
import java.lang.Class;
import java.lang.Override;
import java.lang.String;
import java.lang.SuppressWarnings;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.processing.Generated;

@Generated("androidx.room.RoomProcessor")
@SuppressWarnings({"unchecked", "deprecation"})
public final class AppDatabase_Impl extends AppDatabase {
  private volatile ProjectDao _projectDao;

  private volatile ThreadDao _threadDao;

  private volatile MessageDao _messageDao;

  private volatile ProviderConfigDao _providerConfigDao;

  private volatile AgentDao _agentDao;

  private volatile UserPreferenceDao _userPreferenceDao;

  private volatile ProjectMemoryDao _projectMemoryDao;

  private volatile ToolUsageDao _toolUsageDao;

  @Override
  @NonNull
  protected SupportSQLiteOpenHelper createOpenHelper(@NonNull final DatabaseConfiguration config) {
    final SupportSQLiteOpenHelper.Callback _openCallback = new RoomOpenHelper(config, new RoomOpenHelper.Delegate(2) {
      @Override
      public void createAllTables(@NonNull final SupportSQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `projects` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `instructions` TEXT NOT NULL, `folderUri` TEXT, `rootThreadId` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))");
        db.execSQL("CREATE TABLE IF NOT EXISTS `threads` (`id` TEXT NOT NULL, `projectId` TEXT NOT NULL, `title` TEXT NOT NULL, `kind` TEXT NOT NULL, `parentThreadId` TEXT, `parentMessageId` TEXT, `task` TEXT, `status` TEXT NOT NULL, `report` TEXT, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_threads_projectId` ON `threads` (`projectId`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_threads_parentThreadId` ON `threads` (`parentThreadId`)");
        db.execSQL("CREATE TABLE IF NOT EXISTS `messages` (`id` TEXT NOT NULL, `threadId` TEXT NOT NULL, `role` TEXT NOT NULL, `content` TEXT, `reasoning` TEXT, `toolCallId` TEXT, `toolCallsJson` TEXT, `parentMessageId` TEXT, `taskId` TEXT, `seq` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`threadId`) REFERENCES `threads`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_messages_threadId` ON `messages` (`threadId`)");
        db.execSQL("CREATE TABLE IF NOT EXISTS `providers` (`id` TEXT NOT NULL, `displayName` TEXT NOT NULL, `providerType` TEXT NOT NULL, `baseUrl` TEXT NOT NULL, `apiKeyRef` TEXT NOT NULL, `defaultModel` TEXT NOT NULL, `extraHeadersJson` TEXT, `enabled` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))");
        db.execSQL("CREATE TABLE IF NOT EXISTS `agents` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `providerId` TEXT NOT NULL, `model` TEXT NOT NULL, `systemPrompt` TEXT NOT NULL, `temperature` REAL, `allowedCapabilitiesJson` TEXT NOT NULL, `contextLimit` INTEGER, `maxTurns` INTEGER NOT NULL, `isDefault` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`providerId`) REFERENCES `providers`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_agents_providerId` ON `agents` (`providerId`)");
        db.execSQL("CREATE TABLE IF NOT EXISTS `user_preferences` (`key` TEXT NOT NULL, `value` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`key`))");
        db.execSQL("CREATE TABLE IF NOT EXISTS `project_memory` (`projectId` TEXT NOT NULL, `content` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`projectId`))");
        db.execSQL("CREATE TABLE IF NOT EXISTS `tool_usage_events` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `taskId` TEXT NOT NULL, `threadId` TEXT NOT NULL, `projectId` TEXT NOT NULL, `agentId` TEXT NOT NULL, `toolId` TEXT NOT NULL, `argsJson` TEXT NOT NULL, `durationMs` INTEGER NOT NULL, `success` INTEGER NOT NULL, `error` TEXT, `createdAt` INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_tool_usage_events_taskId` ON `tool_usage_events` (`taskId`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_tool_usage_events_toolId` ON `tool_usage_events` (`toolId`)");
        db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)");
        db.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '067b0df920282cf35e22ab9a016b74f1')");
      }

      @Override
      public void dropAllTables(@NonNull final SupportSQLiteDatabase db) {
        db.execSQL("DROP TABLE IF EXISTS `projects`");
        db.execSQL("DROP TABLE IF EXISTS `threads`");
        db.execSQL("DROP TABLE IF EXISTS `messages`");
        db.execSQL("DROP TABLE IF EXISTS `providers`");
        db.execSQL("DROP TABLE IF EXISTS `agents`");
        db.execSQL("DROP TABLE IF EXISTS `user_preferences`");
        db.execSQL("DROP TABLE IF EXISTS `project_memory`");
        db.execSQL("DROP TABLE IF EXISTS `tool_usage_events`");
        final List<? extends RoomDatabase.Callback> _callbacks = mCallbacks;
        if (_callbacks != null) {
          for (RoomDatabase.Callback _callback : _callbacks) {
            _callback.onDestructiveMigration(db);
          }
        }
      }

      @Override
      public void onCreate(@NonNull final SupportSQLiteDatabase db) {
        final List<? extends RoomDatabase.Callback> _callbacks = mCallbacks;
        if (_callbacks != null) {
          for (RoomDatabase.Callback _callback : _callbacks) {
            _callback.onCreate(db);
          }
        }
      }

      @Override
      public void onOpen(@NonNull final SupportSQLiteDatabase db) {
        mDatabase = db;
        db.execSQL("PRAGMA foreign_keys = ON");
        internalInitInvalidationTracker(db);
        final List<? extends RoomDatabase.Callback> _callbacks = mCallbacks;
        if (_callbacks != null) {
          for (RoomDatabase.Callback _callback : _callbacks) {
            _callback.onOpen(db);
          }
        }
      }

      @Override
      public void onPreMigrate(@NonNull final SupportSQLiteDatabase db) {
        DBUtil.dropFtsSyncTriggers(db);
      }

      @Override
      public void onPostMigrate(@NonNull final SupportSQLiteDatabase db) {
      }

      @Override
      @NonNull
      public RoomOpenHelper.ValidationResult onValidateSchema(
          @NonNull final SupportSQLiteDatabase db) {
        final HashMap<String, TableInfo.Column> _columnsProjects = new HashMap<String, TableInfo.Column>(7);
        _columnsProjects.put("id", new TableInfo.Column("id", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsProjects.put("name", new TableInfo.Column("name", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsProjects.put("instructions", new TableInfo.Column("instructions", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsProjects.put("folderUri", new TableInfo.Column("folderUri", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsProjects.put("rootThreadId", new TableInfo.Column("rootThreadId", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsProjects.put("createdAt", new TableInfo.Column("createdAt", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsProjects.put("updatedAt", new TableInfo.Column("updatedAt", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        final HashSet<TableInfo.ForeignKey> _foreignKeysProjects = new HashSet<TableInfo.ForeignKey>(0);
        final HashSet<TableInfo.Index> _indicesProjects = new HashSet<TableInfo.Index>(0);
        final TableInfo _infoProjects = new TableInfo("projects", _columnsProjects, _foreignKeysProjects, _indicesProjects);
        final TableInfo _existingProjects = TableInfo.read(db, "projects");
        if (!_infoProjects.equals(_existingProjects)) {
          return new RoomOpenHelper.ValidationResult(false, "projects(com.aisandbox.data.db.ProjectEntity).\n"
                  + " Expected:\n" + _infoProjects + "\n"
                  + " Found:\n" + _existingProjects);
        }
        final HashMap<String, TableInfo.Column> _columnsThreads = new HashMap<String, TableInfo.Column>(11);
        _columnsThreads.put("id", new TableInfo.Column("id", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsThreads.put("projectId", new TableInfo.Column("projectId", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsThreads.put("title", new TableInfo.Column("title", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsThreads.put("kind", new TableInfo.Column("kind", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsThreads.put("parentThreadId", new TableInfo.Column("parentThreadId", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsThreads.put("parentMessageId", new TableInfo.Column("parentMessageId", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsThreads.put("task", new TableInfo.Column("task", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsThreads.put("status", new TableInfo.Column("status", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsThreads.put("report", new TableInfo.Column("report", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsThreads.put("createdAt", new TableInfo.Column("createdAt", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsThreads.put("updatedAt", new TableInfo.Column("updatedAt", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        final HashSet<TableInfo.ForeignKey> _foreignKeysThreads = new HashSet<TableInfo.ForeignKey>(1);
        _foreignKeysThreads.add(new TableInfo.ForeignKey("projects", "CASCADE", "NO ACTION", Arrays.asList("projectId"), Arrays.asList("id")));
        final HashSet<TableInfo.Index> _indicesThreads = new HashSet<TableInfo.Index>(2);
        _indicesThreads.add(new TableInfo.Index("index_threads_projectId", false, Arrays.asList("projectId"), Arrays.asList("ASC")));
        _indicesThreads.add(new TableInfo.Index("index_threads_parentThreadId", false, Arrays.asList("parentThreadId"), Arrays.asList("ASC")));
        final TableInfo _infoThreads = new TableInfo("threads", _columnsThreads, _foreignKeysThreads, _indicesThreads);
        final TableInfo _existingThreads = TableInfo.read(db, "threads");
        if (!_infoThreads.equals(_existingThreads)) {
          return new RoomOpenHelper.ValidationResult(false, "threads(com.aisandbox.data.db.ThreadEntity).\n"
                  + " Expected:\n" + _infoThreads + "\n"
                  + " Found:\n" + _existingThreads);
        }
        final HashMap<String, TableInfo.Column> _columnsMessages = new HashMap<String, TableInfo.Column>(11);
        _columnsMessages.put("id", new TableInfo.Column("id", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMessages.put("threadId", new TableInfo.Column("threadId", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMessages.put("role", new TableInfo.Column("role", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMessages.put("content", new TableInfo.Column("content", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMessages.put("reasoning", new TableInfo.Column("reasoning", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMessages.put("toolCallId", new TableInfo.Column("toolCallId", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMessages.put("toolCallsJson", new TableInfo.Column("toolCallsJson", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMessages.put("parentMessageId", new TableInfo.Column("parentMessageId", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMessages.put("taskId", new TableInfo.Column("taskId", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMessages.put("seq", new TableInfo.Column("seq", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsMessages.put("createdAt", new TableInfo.Column("createdAt", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        final HashSet<TableInfo.ForeignKey> _foreignKeysMessages = new HashSet<TableInfo.ForeignKey>(1);
        _foreignKeysMessages.add(new TableInfo.ForeignKey("threads", "CASCADE", "NO ACTION", Arrays.asList("threadId"), Arrays.asList("id")));
        final HashSet<TableInfo.Index> _indicesMessages = new HashSet<TableInfo.Index>(1);
        _indicesMessages.add(new TableInfo.Index("index_messages_threadId", false, Arrays.asList("threadId"), Arrays.asList("ASC")));
        final TableInfo _infoMessages = new TableInfo("messages", _columnsMessages, _foreignKeysMessages, _indicesMessages);
        final TableInfo _existingMessages = TableInfo.read(db, "messages");
        if (!_infoMessages.equals(_existingMessages)) {
          return new RoomOpenHelper.ValidationResult(false, "messages(com.aisandbox.data.db.MessageEntity).\n"
                  + " Expected:\n" + _infoMessages + "\n"
                  + " Found:\n" + _existingMessages);
        }
        final HashMap<String, TableInfo.Column> _columnsProviders = new HashMap<String, TableInfo.Column>(9);
        _columnsProviders.put("id", new TableInfo.Column("id", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsProviders.put("displayName", new TableInfo.Column("displayName", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsProviders.put("providerType", new TableInfo.Column("providerType", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsProviders.put("baseUrl", new TableInfo.Column("baseUrl", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsProviders.put("apiKeyRef", new TableInfo.Column("apiKeyRef", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsProviders.put("defaultModel", new TableInfo.Column("defaultModel", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsProviders.put("extraHeadersJson", new TableInfo.Column("extraHeadersJson", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsProviders.put("enabled", new TableInfo.Column("enabled", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsProviders.put("createdAt", new TableInfo.Column("createdAt", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        final HashSet<TableInfo.ForeignKey> _foreignKeysProviders = new HashSet<TableInfo.ForeignKey>(0);
        final HashSet<TableInfo.Index> _indicesProviders = new HashSet<TableInfo.Index>(0);
        final TableInfo _infoProviders = new TableInfo("providers", _columnsProviders, _foreignKeysProviders, _indicesProviders);
        final TableInfo _existingProviders = TableInfo.read(db, "providers");
        if (!_infoProviders.equals(_existingProviders)) {
          return new RoomOpenHelper.ValidationResult(false, "providers(com.aisandbox.data.db.ProviderConfigEntity).\n"
                  + " Expected:\n" + _infoProviders + "\n"
                  + " Found:\n" + _existingProviders);
        }
        final HashMap<String, TableInfo.Column> _columnsAgents = new HashMap<String, TableInfo.Column>(11);
        _columnsAgents.put("id", new TableInfo.Column("id", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsAgents.put("name", new TableInfo.Column("name", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsAgents.put("providerId", new TableInfo.Column("providerId", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsAgents.put("model", new TableInfo.Column("model", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsAgents.put("systemPrompt", new TableInfo.Column("systemPrompt", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsAgents.put("temperature", new TableInfo.Column("temperature", "REAL", false, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsAgents.put("allowedCapabilitiesJson", new TableInfo.Column("allowedCapabilitiesJson", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsAgents.put("contextLimit", new TableInfo.Column("contextLimit", "INTEGER", false, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsAgents.put("maxTurns", new TableInfo.Column("maxTurns", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsAgents.put("isDefault", new TableInfo.Column("isDefault", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsAgents.put("createdAt", new TableInfo.Column("createdAt", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        final HashSet<TableInfo.ForeignKey> _foreignKeysAgents = new HashSet<TableInfo.ForeignKey>(1);
        _foreignKeysAgents.add(new TableInfo.ForeignKey("providers", "RESTRICT", "NO ACTION", Arrays.asList("providerId"), Arrays.asList("id")));
        final HashSet<TableInfo.Index> _indicesAgents = new HashSet<TableInfo.Index>(1);
        _indicesAgents.add(new TableInfo.Index("index_agents_providerId", false, Arrays.asList("providerId"), Arrays.asList("ASC")));
        final TableInfo _infoAgents = new TableInfo("agents", _columnsAgents, _foreignKeysAgents, _indicesAgents);
        final TableInfo _existingAgents = TableInfo.read(db, "agents");
        if (!_infoAgents.equals(_existingAgents)) {
          return new RoomOpenHelper.ValidationResult(false, "agents(com.aisandbox.data.db.AgentEntity).\n"
                  + " Expected:\n" + _infoAgents + "\n"
                  + " Found:\n" + _existingAgents);
        }
        final HashMap<String, TableInfo.Column> _columnsUserPreferences = new HashMap<String, TableInfo.Column>(3);
        _columnsUserPreferences.put("key", new TableInfo.Column("key", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsUserPreferences.put("value", new TableInfo.Column("value", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsUserPreferences.put("updatedAt", new TableInfo.Column("updatedAt", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        final HashSet<TableInfo.ForeignKey> _foreignKeysUserPreferences = new HashSet<TableInfo.ForeignKey>(0);
        final HashSet<TableInfo.Index> _indicesUserPreferences = new HashSet<TableInfo.Index>(0);
        final TableInfo _infoUserPreferences = new TableInfo("user_preferences", _columnsUserPreferences, _foreignKeysUserPreferences, _indicesUserPreferences);
        final TableInfo _existingUserPreferences = TableInfo.read(db, "user_preferences");
        if (!_infoUserPreferences.equals(_existingUserPreferences)) {
          return new RoomOpenHelper.ValidationResult(false, "user_preferences(com.aisandbox.data.db.UserPreferenceEntity).\n"
                  + " Expected:\n" + _infoUserPreferences + "\n"
                  + " Found:\n" + _existingUserPreferences);
        }
        final HashMap<String, TableInfo.Column> _columnsProjectMemory = new HashMap<String, TableInfo.Column>(3);
        _columnsProjectMemory.put("projectId", new TableInfo.Column("projectId", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsProjectMemory.put("content", new TableInfo.Column("content", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsProjectMemory.put("updatedAt", new TableInfo.Column("updatedAt", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        final HashSet<TableInfo.ForeignKey> _foreignKeysProjectMemory = new HashSet<TableInfo.ForeignKey>(0);
        final HashSet<TableInfo.Index> _indicesProjectMemory = new HashSet<TableInfo.Index>(0);
        final TableInfo _infoProjectMemory = new TableInfo("project_memory", _columnsProjectMemory, _foreignKeysProjectMemory, _indicesProjectMemory);
        final TableInfo _existingProjectMemory = TableInfo.read(db, "project_memory");
        if (!_infoProjectMemory.equals(_existingProjectMemory)) {
          return new RoomOpenHelper.ValidationResult(false, "project_memory(com.aisandbox.data.db.ProjectMemoryEntity).\n"
                  + " Expected:\n" + _infoProjectMemory + "\n"
                  + " Found:\n" + _existingProjectMemory);
        }
        final HashMap<String, TableInfo.Column> _columnsToolUsageEvents = new HashMap<String, TableInfo.Column>(11);
        _columnsToolUsageEvents.put("id", new TableInfo.Column("id", "INTEGER", true, 1, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsToolUsageEvents.put("taskId", new TableInfo.Column("taskId", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsToolUsageEvents.put("threadId", new TableInfo.Column("threadId", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsToolUsageEvents.put("projectId", new TableInfo.Column("projectId", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsToolUsageEvents.put("agentId", new TableInfo.Column("agentId", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsToolUsageEvents.put("toolId", new TableInfo.Column("toolId", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsToolUsageEvents.put("argsJson", new TableInfo.Column("argsJson", "TEXT", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsToolUsageEvents.put("durationMs", new TableInfo.Column("durationMs", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsToolUsageEvents.put("success", new TableInfo.Column("success", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsToolUsageEvents.put("error", new TableInfo.Column("error", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsToolUsageEvents.put("createdAt", new TableInfo.Column("createdAt", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        final HashSet<TableInfo.ForeignKey> _foreignKeysToolUsageEvents = new HashSet<TableInfo.ForeignKey>(0);
        final HashSet<TableInfo.Index> _indicesToolUsageEvents = new HashSet<TableInfo.Index>(2);
        _indicesToolUsageEvents.add(new TableInfo.Index("index_tool_usage_events_taskId", false, Arrays.asList("taskId"), Arrays.asList("ASC")));
        _indicesToolUsageEvents.add(new TableInfo.Index("index_tool_usage_events_toolId", false, Arrays.asList("toolId"), Arrays.asList("ASC")));
        final TableInfo _infoToolUsageEvents = new TableInfo("tool_usage_events", _columnsToolUsageEvents, _foreignKeysToolUsageEvents, _indicesToolUsageEvents);
        final TableInfo _existingToolUsageEvents = TableInfo.read(db, "tool_usage_events");
        if (!_infoToolUsageEvents.equals(_existingToolUsageEvents)) {
          return new RoomOpenHelper.ValidationResult(false, "tool_usage_events(com.aisandbox.data.db.ToolUsageEventEntity).\n"
                  + " Expected:\n" + _infoToolUsageEvents + "\n"
                  + " Found:\n" + _existingToolUsageEvents);
        }
        return new RoomOpenHelper.ValidationResult(true, null);
      }
    }, "067b0df920282cf35e22ab9a016b74f1", "52ce9d2057782653201eafd93d695bf1");
    final SupportSQLiteOpenHelper.Configuration _sqliteConfig = SupportSQLiteOpenHelper.Configuration.builder(config.context).name(config.name).callback(_openCallback).build();
    final SupportSQLiteOpenHelper _helper = config.sqliteOpenHelperFactory.create(_sqliteConfig);
    return _helper;
  }

  @Override
  @NonNull
  protected InvalidationTracker createInvalidationTracker() {
    final HashMap<String, String> _shadowTablesMap = new HashMap<String, String>(0);
    final HashMap<String, Set<String>> _viewTables = new HashMap<String, Set<String>>(0);
    return new InvalidationTracker(this, _shadowTablesMap, _viewTables, "projects","threads","messages","providers","agents","user_preferences","project_memory","tool_usage_events");
  }

  @Override
  public void clearAllTables() {
    super.assertNotMainThread();
    final SupportSQLiteDatabase _db = super.getOpenHelper().getWritableDatabase();
    final boolean _supportsDeferForeignKeys = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP;
    try {
      if (!_supportsDeferForeignKeys) {
        _db.execSQL("PRAGMA foreign_keys = FALSE");
      }
      super.beginTransaction();
      if (_supportsDeferForeignKeys) {
        _db.execSQL("PRAGMA defer_foreign_keys = TRUE");
      }
      _db.execSQL("DELETE FROM `projects`");
      _db.execSQL("DELETE FROM `threads`");
      _db.execSQL("DELETE FROM `messages`");
      _db.execSQL("DELETE FROM `agents`");
      _db.execSQL("DELETE FROM `providers`");
      _db.execSQL("DELETE FROM `user_preferences`");
      _db.execSQL("DELETE FROM `project_memory`");
      _db.execSQL("DELETE FROM `tool_usage_events`");
      super.setTransactionSuccessful();
    } finally {
      super.endTransaction();
      if (!_supportsDeferForeignKeys) {
        _db.execSQL("PRAGMA foreign_keys = TRUE");
      }
      _db.query("PRAGMA wal_checkpoint(FULL)").close();
      if (!_db.inTransaction()) {
        _db.execSQL("VACUUM");
      }
    }
  }

  @Override
  @NonNull
  protected Map<Class<?>, List<Class<?>>> getRequiredTypeConverters() {
    final HashMap<Class<?>, List<Class<?>>> _typeConvertersMap = new HashMap<Class<?>, List<Class<?>>>();
    _typeConvertersMap.put(ProjectDao.class, ProjectDao_Impl.getRequiredConverters());
    _typeConvertersMap.put(ThreadDao.class, ThreadDao_Impl.getRequiredConverters());
    _typeConvertersMap.put(MessageDao.class, MessageDao_Impl.getRequiredConverters());
    _typeConvertersMap.put(ProviderConfigDao.class, ProviderConfigDao_Impl.getRequiredConverters());
    _typeConvertersMap.put(AgentDao.class, AgentDao_Impl.getRequiredConverters());
    _typeConvertersMap.put(UserPreferenceDao.class, UserPreferenceDao_Impl.getRequiredConverters());
    _typeConvertersMap.put(ProjectMemoryDao.class, ProjectMemoryDao_Impl.getRequiredConverters());
    _typeConvertersMap.put(ToolUsageDao.class, ToolUsageDao_Impl.getRequiredConverters());
    return _typeConvertersMap;
  }

  @Override
  @NonNull
  public Set<Class<? extends AutoMigrationSpec>> getRequiredAutoMigrationSpecs() {
    final HashSet<Class<? extends AutoMigrationSpec>> _autoMigrationSpecsSet = new HashSet<Class<? extends AutoMigrationSpec>>();
    return _autoMigrationSpecsSet;
  }

  @Override
  @NonNull
  public List<Migration> getAutoMigrations(
      @NonNull final Map<Class<? extends AutoMigrationSpec>, AutoMigrationSpec> autoMigrationSpecs) {
    final List<Migration> _autoMigrations = new ArrayList<Migration>();
    return _autoMigrations;
  }

  @Override
  public ProjectDao projectDao() {
    if (_projectDao != null) {
      return _projectDao;
    } else {
      synchronized(this) {
        if(_projectDao == null) {
          _projectDao = new ProjectDao_Impl(this);
        }
        return _projectDao;
      }
    }
  }

  @Override
  public ThreadDao threadDao() {
    if (_threadDao != null) {
      return _threadDao;
    } else {
      synchronized(this) {
        if(_threadDao == null) {
          _threadDao = new ThreadDao_Impl(this);
        }
        return _threadDao;
      }
    }
  }

  @Override
  public MessageDao messageDao() {
    if (_messageDao != null) {
      return _messageDao;
    } else {
      synchronized(this) {
        if(_messageDao == null) {
          _messageDao = new MessageDao_Impl(this);
        }
        return _messageDao;
      }
    }
  }

  @Override
  public ProviderConfigDao providerConfigDao() {
    if (_providerConfigDao != null) {
      return _providerConfigDao;
    } else {
      synchronized(this) {
        if(_providerConfigDao == null) {
          _providerConfigDao = new ProviderConfigDao_Impl(this);
        }
        return _providerConfigDao;
      }
    }
  }

  @Override
  public AgentDao agentDao() {
    if (_agentDao != null) {
      return _agentDao;
    } else {
      synchronized(this) {
        if(_agentDao == null) {
          _agentDao = new AgentDao_Impl(this);
        }
        return _agentDao;
      }
    }
  }

  @Override
  public UserPreferenceDao userPreferenceDao() {
    if (_userPreferenceDao != null) {
      return _userPreferenceDao;
    } else {
      synchronized(this) {
        if(_userPreferenceDao == null) {
          _userPreferenceDao = new UserPreferenceDao_Impl(this);
        }
        return _userPreferenceDao;
      }
    }
  }

  @Override
  public ProjectMemoryDao projectMemoryDao() {
    if (_projectMemoryDao != null) {
      return _projectMemoryDao;
    } else {
      synchronized(this) {
        if(_projectMemoryDao == null) {
          _projectMemoryDao = new ProjectMemoryDao_Impl(this);
        }
        return _projectMemoryDao;
      }
    }
  }

  @Override
  public ToolUsageDao toolUsageDao() {
    if (_toolUsageDao != null) {
      return _toolUsageDao;
    } else {
      synchronized(this) {
        if(_toolUsageDao == null) {
          _toolUsageDao = new ToolUsageDao_Impl(this);
        }
        return _toolUsageDao;
      }
    }
  }
}
