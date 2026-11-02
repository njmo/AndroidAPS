package app.aaps.plugins.sync.external

import app.aaps.core.data.model.BCR
import app.aaps.core.data.model.BS
import app.aaps.core.data.model.CA
import app.aaps.core.data.model.DS
import app.aaps.core.data.model.EB
import app.aaps.core.data.model.EPS
import app.aaps.core.data.model.GV
import app.aaps.core.data.model.PS
import app.aaps.core.data.model.RM
import app.aaps.core.data.model.TB
import app.aaps.core.data.model.TE
import app.aaps.core.data.model.TT

/** JSON objects for the broadcast contract, independent of the platform's JSON implementation. */
interface ExternalBroadcastSerializer {

    fun serialize(value: GV): String
    fun serialize(value: DS): String
    fun serialize(value: BS): String
    fun serialize(value: CA): String
    fun serialize(value: BCR): String
    fun serialize(value: TT): String
    fun serialize(value: TE): String
    suspend fun serialize(value: TB): String?
    suspend fun serialize(value: EB): String?
    fun serialize(value: PS): String
    fun serialize(value: EPS): String
    fun serialize(value: RM): String
}
