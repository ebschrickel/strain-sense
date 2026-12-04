package com.resonantlabs.strainsense;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.google.android.play.agesignals.AgeSignalsAccessRequest;
import com.google.android.play.agesignals.AgeSignalsException;
import com.google.android.play.agesignals.AgeSignalsManager;
import com.google.android.play.agesignals.AgeSignalsManagerFactory;
import com.google.android.play.agesignals.AgeSignalsRequest;
import com.google.android.play.agesignals.model.AgeSignalsStatus;

/**
 * Hands the raw Play Age Signals range to JS (src/ageSignal.js), which owns
 * what the app does with it. Kept deliberately thin: no classification here.
 * Play's terms limit the signal to age-appropriate experiences, so nothing is
 * logged or sent anywhere.
 *
 * Since library 0.0.4 Play needs requestAgeSignalsAccess(Activity) first (it
 * may show Play's own sharing prompt); the range is read only when SHARED.
 * Same contract as the iOS plugin in AppDelegate.swift:
 *   SHARED                 -> resolve {ageLower, ageUpper}
 *   NOT_SHARED             -> resolve {}   (no knowledge: UNKNOWN)
 *   VERIFICATION_REQUIRED,
 *   UNSPECIFIED, failure   -> reject       (JS keeps the last known answer)
 */
@CapacitorPlugin(name = "StrainSenseAgeSignals")
public class AgeSignalsPlugin extends Plugin {

    @PluginMethod
    public void check(PluginCall call) {
        if (getActivity() == null) {
            call.reject("No activity to request age signals from");
            return;
        }
        AgeSignalsManager manager = AgeSignalsManagerFactory.create(getContext());
        AgeSignalsAccessRequest request = AgeSignalsAccessRequest.builder()
            .setActivity(getActivity())
            .build();
        manager.requestAgeSignalsAccess(request)
            .addOnSuccessListener(access -> {
                Integer status = access.ageSignalsStatus();
                if (status != null && status == AgeSignalsStatus.SHARED) {
                    readRange(manager, call);
                } else if (status != null && status == AgeSignalsStatus.NOT_SHARED) {
                    JSObject out = new JSObject();
                    out.put("status", "not_shared");
                    call.resolve(out);
                } else {
                    String why = status != null && status == AgeSignalsStatus.VERIFICATION_REQUIRED
                        ? "VERIFICATION_REQUIRED" : "UNSPECIFIED";
                    call.reject("Age signal not available yet", why);
                }
            })
            .addOnFailureListener(e -> fail(call, e));
    }

    private void readRange(AgeSignalsManager manager, PluginCall call) {
        manager.checkAgeSignals(AgeSignalsRequest.builder().build())
            .addOnSuccessListener(result -> {
                JSObject out = new JSObject();
                out.put("status", "shared");
                out.put("ageLower", result.ageLower());
                out.put("ageUpper", result.ageUpper());
                call.resolve(out);
            })
            .addOnFailureListener(e -> fail(call, e));
    }

    private static void fail(PluginCall call, Exception e) {
        String code = e instanceof AgeSignalsException
            ? String.valueOf(((AgeSignalsException) e).getErrorCode())
            : "UNKNOWN";
        call.reject("Age signal unavailable", code, e);
    }
}
