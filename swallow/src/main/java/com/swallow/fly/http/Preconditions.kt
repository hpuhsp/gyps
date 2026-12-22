package com.swallow.fly.http

/**
 * @Description:
 * @Author: Hsp
 * @Email: 1101121039@qq.com
 * @CreateTime: 2020/9/16 16:22
 * @UpdateRemark: 3.0.0-alpha10：Java → Kotlin（object + @JvmStatic，保留全部静态方法 ABI 与重载）
 */
object Preconditions {

    @JvmStatic
    fun checkArgument(expression: Boolean) {
        if (!expression) {
            throw IllegalArgumentException()
        }
    }

    @JvmStatic
    fun checkArgument(expression: Boolean, errorMessage: Any?) {
        if (!expression) {
            throw IllegalArgumentException(errorMessage?.toString() ?: "null")
        }
    }

    @JvmStatic
    fun checkArgument(
        expression: Boolean,
        errorMessageTemplate: String?,
        vararg errorMessageArgs: Any?
    ) {
        if (!expression) {
            throw IllegalArgumentException(format(errorMessageTemplate, *errorMessageArgs))
        }
    }

    @JvmStatic
    fun checkState(expression: Boolean) {
        if (!expression) {
            throw IllegalStateException()
        }
    }

    @JvmStatic
    fun checkState(expression: Boolean, errorMessage: Any?) {
        if (!expression) {
            throw IllegalStateException(errorMessage?.toString() ?: "null")
        }
    }

    @JvmStatic
    fun checkState(
        expression: Boolean,
        errorMessageTemplate: String?,
        vararg errorMessageArgs: Any?
    ) {
        if (!expression) {
            throw IllegalStateException(format(errorMessageTemplate, *errorMessageArgs))
        }
    }

    @JvmStatic
    fun <T> checkNotNull(reference: T?): T {
        if (reference == null) {
            throw NullPointerException()
        }
        return reference
    }

    @JvmStatic
    fun <T> checkNotNull(reference: T?, errorMessage: Any?): T {
        if (reference == null) {
            throw NullPointerException(errorMessage?.toString() ?: "null")
        }
        return reference
    }

    @JvmStatic
    fun <T> checkNotNull(
        reference: T?,
        errorMessageTemplate: String?,
        vararg errorMessageArgs: Any?
    ): T {
        if (reference == null) {
            throw NullPointerException(format(errorMessageTemplate, *errorMessageArgs))
        }
        return reference
    }

    @JvmStatic
    fun checkElementIndex(index: Int, size: Int): Int {
        return checkElementIndex(index, size, "index")
    }

    @JvmStatic
    fun checkElementIndex(index: Int, size: Int, desc: String?): Int {
        return if (index >= 0 && index < size) {
            index
        } else {
            throw IndexOutOfBoundsException(badElementIndex(index, size, desc))
        }
    }

    private fun badElementIndex(index: Int, size: Int, desc: String?): String {
        return if (index < 0) {
            format("%s (%s) must not be negative", desc, index)
        } else if (size < 0) {
            throw IllegalArgumentException("negative size: $size")
        } else {
            format("%s (%s) must be less than size (%s)", desc, index, size)
        }
    }

    @JvmStatic
    fun checkPositionIndex(index: Int, size: Int): Int {
        return checkPositionIndex(index, size, "index")
    }

    @JvmStatic
    fun checkPositionIndex(index: Int, size: Int, desc: String?): Int {
        return if (index >= 0 && index <= size) {
            index
        } else {
            throw IndexOutOfBoundsException(badPositionIndex(index, size, desc))
        }
    }

    private fun badPositionIndex(index: Int, size: Int, desc: String?): String {
        return if (index < 0) {
            format("%s (%s) must not be negative", desc, index)
        } else if (size < 0) {
            throw IllegalArgumentException("negative size: $size")
        } else {
            format("%s (%s) must not be greater than size (%s)", desc, index, size)
        }
    }

    @JvmStatic
    fun checkPositionIndexes(start: Int, end: Int, size: Int) {
        if (start < 0 || end < start || end > size) {
            throw IndexOutOfBoundsException(badPositionIndexes(start, end, size))
        }
    }

    private fun badPositionIndexes(start: Int, end: Int, size: Int): String {
        return if (start in 0..size) {
            if (end in 0..size) {
                format(
                    "end index (%s) must not be less than start index (%s)",
                    end,
                    start
                )
            } else {
                badPositionIndex(end, size, "end index")
            }
        } else {
            badPositionIndex(start, size, "start index")
        }
    }

    @JvmStatic
    fun format(template: String?, vararg args: Any?): String {
        val text = template ?: "null"
        val builder = StringBuilder(text.length + 16 * args.size)
        var templateStart = 0
        var i = 0
        while (i < args.size) {
            val placeholderStart = text.indexOf("%s", templateStart)
            if (placeholderStart == -1) {
                break
            }
            builder.append(text.substring(templateStart, placeholderStart))
            builder.append(args[i++])
            templateStart = placeholderStart + 2
        }
        builder.append(text.substring(templateStart))
        if (i < args.size) {
            builder.append(" [")
            builder.append(args[i++])
            while (i < args.size) {
                builder.append(", ")
                builder.append(args[i++])
            }
            builder.append(']')
        }
        return builder.toString()
    }
}
