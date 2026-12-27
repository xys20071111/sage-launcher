# Room creates generated WorkDatabase implementations reflectively. The
# WorkManager 2.7.0 transitively used by ML Kit has a class-only keep rule that
# does not preserve no-arg constructors under current R8 full-mode semantics.
-keep class * extends androidx.room.RoomDatabase { void <init>(); }

# WorkManager also loads input mergers reflectively and its transitive 2.7.0
# consumer rule has the same constructor omission.
-keep class * extends androidx.work.InputMerger { void <init>(); }
