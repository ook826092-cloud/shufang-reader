#ifndef SHUFANG_MOBI_BUDGET_H
#define SHUFANG_MOBI_BUDGET_H
#include <stddef.h>
#ifdef _WIN32
#define SHUFANG_EXPORT __declspec(dllexport)
#else
#define SHUFANG_EXPORT __attribute__((visibility("default")))
#endif
#ifdef __cplusplus
extern "C" {
#endif
void *shufang_mobi_malloc(size_t size);
void *shufang_mobi_calloc(size_t count, size_t size);
void *shufang_mobi_realloc(void *ptr, size_t size);
void shufang_mobi_free(void *ptr);
char *shufang_mobi_strdup(const char *text);
SHUFANG_EXPORT void shufang_mobi_budget_begin(void);
SHUFANG_EXPORT int shufang_mobi_budget_exceeded(void);
#ifdef __cplusplus
}
#endif
#ifdef SHUFANG_MOBI_WRAP_ALLOC
#define malloc shufang_mobi_malloc
#define calloc shufang_mobi_calloc
#define realloc shufang_mobi_realloc
#define free shufang_mobi_free
#define strdup shufang_mobi_strdup
#endif
#endif
