/**
 * Copyright (C) 2017 Tony Shen.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.swallow.fly.ext

import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** 共享线程安全 Gson 实例（3.0.0-alpha06：替代每属性 new Gson()）。 */
@PublishedApi
internal val SHARED_GSON: Gson by lazy { Gson() }

inline fun <reified T> SharedPreferences.gson(defaultValue: T, key: String? = null) =
        object : ReadWriteProperty<Any, T> {

            override fun getValue(thisRef: Any, property: KProperty<*>): T {

                val s = getString(key ?: property.name, "") ?: ""

                return if (s.isBlank()) defaultValue else SHARED_GSON.fromJson(s, T::class.java)
            }

            override fun setValue(thisRef: Any, property: KProperty<*>, value: T) =
                    edit().putString(key ?: property.name, SHARED_GSON.toJson(value)).apply()
        }

inline fun <reified T> SharedPreferences.gsonList(key: String? = null) =
        object : ReadWriteProperty<Any, List<T>> {

            override fun getValue(thisRef: Any, property: KProperty<*>): List<T> {

                val s = getString(key ?: property.name, "") ?: ""

                return if (s.isBlank()) emptyList() else SHARED_GSON.fromJson<List<T>>(s, object : TypeToken<List<T>>() {}.type)
            }

            override fun setValue(thisRef: Any, property: KProperty<*>, value: List<T>) =
                    edit().putString(key ?: property.name, SHARED_GSON.toJson(value)).apply()
        }