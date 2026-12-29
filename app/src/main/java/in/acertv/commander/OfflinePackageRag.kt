package `in`.acertv.commander

import android.content.Context
import org.json.JSONObject

/** Offline retrieval-augmented package guidance. The curated database ships in the APK. */
internal data class PackageAssessment(val label:String,val risk:String,val explanation:String,val confidence:String)

internal object OfflinePackageRag {
    private data class Entry(val packageName:String,val label:String,val risk:String,val explanation:String,val tags:Set<String>)
    @Volatile private var cachedEntries:List<Entry>?=null

    fun assess(context:Context, packageName:String):PackageAssessment {
        val entries=load(context)
        val exact=entries.firstOrNull{it.packageName.equals(packageName,ignoreCase=true)}
        if(exact!=null) return PackageAssessment(exact.label,exact.risk,exact.explanation,"Exact package-ID match")
        val query=tokenize(packageName)
        val best=entries.map{entry->
            val corpus=tokenize(entry.packageName+" "+entry.label+" "+entry.explanation+" "+entry.tags.joinToString(" "))
            entry to query.count{it in corpus}
        }.filter{it.second>0}.maxByOrNull{it.second}
        if(best!=null && best.second>=2) return PackageAssessment(
            "Related package • review only","AMBER • not certified for removal",
            "Related offline guidance: ${best.first.explanation} Similarity is not proof that this package has the same function.",
            "Related-term retrieval"
        )
        return PackageAssessment("Unknown system package","RED • do not disable",
            "No exact entry was found in the bundled database. Its role and dependencies are unknown. Keep it enabled and research the exact package before considering any change.",
            "No reliable match")
    }

    private fun load(context:Context):List<Entry> {
        cachedEntries?.let{return it}
        return synchronized(this){
            cachedEntries?.let{return@synchronized it}
            val parsed=runCatching{
                val root=JSONObject(context.assets.open("package_intelligence.json").bufferedReader().use{it.readText()})
                val array=root.getJSONArray("packages")
                buildList{
                    for(i in 0 until array.length()){
                        val item=array.getJSONObject(i); val tags=item.optJSONArray("tags")
                        add(Entry(item.getString("package"),item.getString("label"),item.getString("risk"),item.getString("explanation"),
                            buildSet{if(tags!=null)for(j in 0 until tags.length())add(tags.getString(j).lowercase())}))
                    }
                }
            }.getOrElse{emptyList()}
            cachedEntries=parsed; parsed
        }
    }
    private fun tokenize(value:String):Set<String> =
        value.lowercase().split(Regex("[^a-z0-9]+")).filter{it.length>2}.toSet()
}
