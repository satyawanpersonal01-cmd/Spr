#include <jni.h>
#include <string>
#include <vector>
#include <cstdlib>
#include "node.h"

extern "C" JNIEXPORT jint JNICALL
Java_com_autoeditor_app_AutoEditorService_startNodeWithArguments(
        JNIEnv *env,
        jobject /* this */,
        jobjectArray arguments) {

    jsize argc = env->GetArrayLength(arguments);
    std::vector<std::string> args_storage;
    args_storage.reserve(argc);

    int c_args_size = 0;
    for (jsize i = 0; i < argc; i++) {
        auto str = (jstring) env->GetObjectArrayElement(arguments, i);
        const char *raw = env->GetStringUTFChars(str, nullptr);
        args_storage.emplace_back(raw);
        c_args_size += args_storage.back().size() + 1;
        env->ReleaseStringUTFChars(str, raw);
        env->DeleteLocalRef(str);
    }

    char *args_buffer = (char *) calloc(c_args_size, sizeof(char));
    std::vector<char *> argv(argc);
    char *cursor = args_buffer;
    for (jsize i = 0; i < argc; i++) {
        memcpy(cursor, args_storage[i].c_str(), args_storage[i].size());
        argv[i] = cursor;
        cursor += args_storage[i].size() + 1;
    }

    int result = node::Start(argc, argv.data());
    free(args_buffer);
    return result;
}
