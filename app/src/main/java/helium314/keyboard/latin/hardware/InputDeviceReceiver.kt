/*
 * Copyright (C) 2012 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package helium314.keyboard.latin.hardware

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

// Source: https://raw.githubusercontent.com/aosp-mirror/platform_frameworks_base/main/packages/InputDevices/src/com/android/inputdevices/InputDeviceReceiver.java#InputDeviceReceiver
// Android reads only this receiver's meta-data (the hardware layouts); nothing is received.
class InputDeviceReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Nothing to do at this time.
    }
}
