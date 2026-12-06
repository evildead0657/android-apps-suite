package app.callercompass

import android.telecom.Call
import android.telecom.CallScreeningService

class CallerScreeningService : CallScreeningService() {
    override fun onScreenCall(callDetails: Call.Details) {
        // Android requires the user to grant Caller ID & spam role before this service is used.
        // This release never blocks a call; it only keeps local lookup/reporting data available.
        respondToCall(callDetails, CallResponse.Builder().build())
    }
}
