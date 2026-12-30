# kotlinx.serialization keeps its own generated serializers via consumer rules.
# Room creates WorkManager's generated database by name and invokes its no-arg constructor.
-keep class androidx.work.impl.WorkDatabase_Impl {
    public <init>();
}
