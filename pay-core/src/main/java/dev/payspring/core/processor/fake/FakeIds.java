/*
 * Copyright 2026 Carl Naddy
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package dev.payspring.core.processor.fake;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Deterministic id generator for {@link FakePaymentProcessor}: a plain
 * per-instance counter, so a fresh processor always produces
 * {@code fake_cus_1}, {@code fake_cus_2}, … in the same order. No wall-clock, no
 * randomness — a test that creates the same objects in the same order gets the
 * same ids every run.
 */
public final class FakeIds {

    private final AtomicLong sequence = new AtomicLong(0);

    /** The next raw sequence number (1, 2, 3, …). */
    public long nextNumber() {
        return sequence.incrementAndGet();
    }

    /** {@code prefix + "_" + n}, e.g. {@code next("fake_cus")} → {@code "fake_cus_1"}. */
    public String next(String prefix) {
        return prefix + "_" + nextNumber();
    }
}
