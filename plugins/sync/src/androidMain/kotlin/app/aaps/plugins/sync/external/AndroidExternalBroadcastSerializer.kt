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
import app.aaps.core.interfaces.profile.ProfileFunction
import app.aaps.core.interfaces.profile.ProfileUtil
import app.aaps.core.interfaces.utils.DateUtil
import app.aaps.core.interfaces.utils.DecimalFormatter
import app.aaps.plugins.sync.xdrip.extensions.toJson
import app.aaps.plugins.sync.xdrip.extensions.toXdripJson
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn

/** Reuses the existing serializers to preserve the JSON received by external Android apps. */
@ContributesBinding(AppScope::class)
@SingleIn(AppScope::class)
@Inject
class AndroidExternalBroadcastSerializer(
    private val dateUtil: DateUtil,
    private val decimalFormatter: DecimalFormatter,
    private val profileFunction: ProfileFunction,
    private val profileUtil: ProfileUtil
) : ExternalBroadcastSerializer {

    override fun serialize(value: GV): String = value.toXdripJson().toString()

    override fun serialize(value: DS): String = value.toJson(dateUtil).toString()

    override fun serialize(value: BS): String = value.toJson(true, dateUtil).toString()

    override fun serialize(value: CA): String = value.toJson(true, dateUtil).toString()

    override fun serialize(value: BCR): String = value.toJson(true, dateUtil, profileUtil).toString()

    override fun serialize(value: TT): String = value.toJson(true, dateUtil, profileUtil).toString()

    override fun serialize(value: TE): String = value.toJson(true, dateUtil).toString()

    override suspend fun serialize(value: TB): String? = value.toJson(true, profileFunction.getProfile(value.timestamp), dateUtil)?.toString()

    override suspend fun serialize(value: EB): String? = value.toJson(true, profileFunction.getProfile(value.timestamp), dateUtil)?.toString()

    override fun serialize(value: PS): String = value.toJson(true, dateUtil, decimalFormatter).toString()

    override fun serialize(value: EPS): String = value.toJson(true, dateUtil).toString()

    override fun serialize(value: RM): String = value.toJson(true, dateUtil).toString()
}
