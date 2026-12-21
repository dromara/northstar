<script setup lang="ts">
import { ref, onMounted, onUnmounted, watch } from "vue";
import * as monaco from "monaco-editor";
import { useI18n } from "vue-i18n";
import * as prettier from "prettier/standalone";
import * as parserBabel from "prettier/plugins/babel";
import * as parserEstree from "prettier/plugins/estree";
import * as parserTypeScript from "prettier/plugins/typescript";
import { klinechartsTypes, domTypes } from "./klinecharts-types";

interface Props {
  modelValue: string;
  placeholder?: string;
}

const props = withDefaults(defineProps<Props>(), {
  placeholder: ""
});

const emit = defineEmits<{
  "update:modelValue": [value: string];
  save: [];
  paste: [];
  deleteLine: [];
}>();

const { t } = useI18n();
const editorRef = ref<HTMLElement>();
let editor: monaco.editor.IStandaloneCodeEditor | null = null;
let disposables: (() => void)[] = [];

/** 初始化 Monaco 类型定义 */
const initTypeDefinitions = () => {
  // monaco 0.55 的类型声明将 languages.typescript 标记为废弃桩，但运行时 API 仍然可用
  const monacoTs = (monaco.languages as any).typescript;
  const compilerOptions = {
    target: monacoTs.ScriptTarget.ES2020,
    allowNonTsExtensions: true,
    noEmit: true,
    moduleResolution: monacoTs.ModuleResolutionKind.NodeJs,
    lib: ["es2020", "dom"],
    strict: false,
    noImplicitAny: false
  };

  // 为 TypeScript 设置编译器选项
  monacoTs.typescriptDefaults.setCompilerOptions(compilerOptions);
  // 为 JavaScript 设置相同的编译器选项
  monacoTs.javascriptDefaults.setCompilerOptions(compilerOptions);

  // 为 TypeScript 添加类型定义
  monacoTs.typescriptDefaults.addExtraLib(klinechartsTypes, "klinecharts.d.ts");
  monacoTs.typescriptDefaults.addExtraLib(domTypes, "dom.d.ts");

  // 为 JavaScript 添加相同的类型定义
  monacoTs.javascriptDefaults.addExtraLib(klinechartsTypes, "klinecharts.d.ts");
  monacoTs.javascriptDefaults.addExtraLib(domTypes, "dom.d.ts");
};

/** 自定义主题 */
const initTheme = () => {
  monaco.editor.defineTheme("northstarDark", {
    base: "vs-dark",
    inherit: true,
    rules: [
      // VS Code Dark+ 主题配色
      // 关键字：const, let, var, function, return, if, for 等
      { token: "keyword", foreground: "569CD6" },
      { token: "keyword.control", foreground: "C586C0" },
      { token: "keyword.control.flow", foreground: "C586C0" },
      // 字符串
      { token: "string", foreground: "CE9178" },
      { token: "string.quote", foreground: "CE9178" },
      // 数字
      { token: "number", foreground: "B5CEA8" },
      // 注释
      { token: "comment", foreground: "6A9955", fontStyle: "italic" },
      { token: "comment.doc", foreground: "6A9955", fontStyle: "italic" },
      // 函数/方法名
      { token: "function", foreground: "DCDCAA" },
      { token: "function.call", foreground: "DCDCAA" },
      { token: "function.member", foreground: "DCDCAA" },
      // 类型定义
      { token: "type", foreground: "4EC9B0" },
      { token: "type.identifier", foreground: "4EC9B0" },
      { token: "interface", foreground: "4EC9B0" },
      { token: "class", foreground: "4EC9B0" },
      // 常量名（声明时）
      { token: "readonly", foreground: "4FC1FF" },
      { token: "constant", foreground: "ffffff" },
      // 变量名（声明时）
      { token: "variable", foreground: "9CDCFE" },
      { token: "variable.name", foreground: "9CDCFE" },
      { token: "variable.other", foreground: "9CDCFE" },
      // 参数
      { token: "parameter", foreground: "9CDCFE" },
      { token: "identifier", foreground: "9CDCFE" },
      // 属性访问：kLineData.close 中的 close
      { token: "property", foreground: "9CDCFE" },
      { token: "property.member", foreground: "9CDCFE" },
      { token: "property.declaration", foreground: "9CDCFE" },
      // 成员访问和方法调用
      { token: "member", foreground: "DCDCAA" },
      // 运算符
      { token: "operator", foreground: "D4D4D4" },
      { token: "operator.assign", foreground: "D4D4D4" },
      // 标点符号
      { token: "delimiter", foreground: "D4D4D4" },
      { token: "delimiter.bracket", foreground: "FFD700" },
      { token: "delimiter.parenthesis", foreground: "D4D4D4" },
      // 正则表达式
      { token: "regexp", foreground: "D16969" },
      // 标签（ JSX/TSX ）
      { token: "tag", foreground: "569CD6" },
      { token: "tag.attribute", foreground: "9CDCFE" }
    ],
    colors: {
      // VS Code Dark+ 主题基础颜色
      "editor.background": "#1E1E1E",
      "editor.foreground": "#D4D4D4",
      "editor.lineHighlightBackground": "#2A2D2E",
      "editorLineNumber.foreground": "#858585",
      "editorLineNumber.activeForeground": "#C6C6C6",
      "editor.selectionBackground": "#264F78",
      "editor.selectionHighlightBackground": "#ADD6FF26",
      "editor.inactiveSelectionBackground": "#3A3D41",
      "editor.wordHighlightBackground": "#575757B8",
      "editor.wordHighlightStrongBackground": "#004972B8",
      "editorCursor.foreground": "#AEAFAD",
      "editorCursor.background": "#1E1E1E",
      // 补全/提示框
      "editorSuggestWidget.background": "#252526",
      "editorSuggestWidget.border": "#454545",
      "editorSuggestWidget.foreground": "#D4D4D4",
      "editorSuggestWidget.selectedBackground": "#094771",
      "editorSuggestWidget.selectedForeground": "#FFFFFF",
      "editorSuggestWidget.highlightForeground": "#0097FB",
      // 悬停提示
      "editorHoverWidget.background": "#252526",
      "editorHoverWidget.border": "#454545",
      "editorHoverWidget.foreground": "#D4D4D4",
      // 匹配高亮
      "editorBracketMatch.background": "#0064001A",
      "editorBracketMatch.border": "#888888",
      // 查找匹配
      "editor.findMatchBackground": "#515C6A",
      "editor.findMatchHighlightBackground": "#EA5C0055",
      "editor.findRangeHighlightBackground": "#3A3D4166",
      // 错误/警告波浪线
      "editorError.foreground": "#F48771",
      "editorWarning.foreground": "#CCA700",
      "editorInfo.foreground": "#75BEFF",
      // 行号栏
      "editorGutter.background": "#1E1E1E",
      "editorGutter.modifiedBackground": "#1B81A8",
      "editorGutter.addedBackground": "#487E02",
      "editorGutter.deletedBackground": "#F85149"
    }
  });
};

/** 注册代码补全 */
const initCompletionProvider = () => {
  const provider = monaco.languages.registerCompletionItemProvider("typescript", {
    triggerCharacters: ["."],
    provideCompletionItems: (model, position) => {
      const lineContent = model.getLineContent(position.lineNumber);
      const beforeCursor = lineContent.substring(0, position.column - 1);
      const word = model.getWordUntilPosition(position);

      const range = {
        startLineNumber: position.lineNumber,
        endLineNumber: position.lineNumber,
        startColumn: word.startColumn,
        endColumn: word.endColumn
      };

      // 属性访问补全
      if (beforeCursor.endsWith("kLineData.")) {
        return {
          suggestions: [
            {
              label: "open",
              kind: monaco.languages.CompletionItemKind.Property,
              detail: "number - 开盘价",
              insertText: "open",
              range
            },
            {
              label: "high",
              kind: monaco.languages.CompletionItemKind.Property,
              detail: "number - 最高价",
              insertText: "high",
              range
            },
            {
              label: "low",
              kind: monaco.languages.CompletionItemKind.Property,
              detail: "number - 最低价",
              insertText: "low",
              range
            },
            {
              label: "close",
              kind: monaco.languages.CompletionItemKind.Property,
              detail: "number - 收盘价",
              insertText: "close",
              range
            },
            {
              label: "volume",
              kind: monaco.languages.CompletionItemKind.Property,
              detail: "number? - 成交量",
              insertText: "volume",
              range
            },
            {
              label: "timestamp",
              kind: monaco.languages.CompletionItemKind.Property,
              detail: "number - 时间戳",
              insertText: "timestamp",
              range
            }
          ]
        };
      }

      if (beforeCursor.endsWith("indicator.")) {
        return {
          suggestions: [
            {
              label: "calcParams",
              kind: monaco.languages.CompletionItemKind.Property,
              detail: "any[] - 计算参数",
              insertText: "calcParams",
              range
            },
            {
              label: "figures",
              kind: monaco.languages.CompletionItemKind.Property,
              detail: "IndicatorFigure[] - 图形配置",
              insertText: "figures",
              range
            },
            {
              label: "result",
              kind: monaco.languages.CompletionItemKind.Property,
              detail: "any[] - 计算结果",
              insertText: "result",
              range
            },
            {
              label: "name",
              kind: monaco.languages.CompletionItemKind.Property,
              detail: "string - 指标名称",
              insertText: "name",
              range
            },
            {
              label: "shortName",
              kind: monaco.languages.CompletionItemKind.Property,
              detail: "string - 简称",
              insertText: "shortName",
              range
            }
          ]
        };
      }

      if (beforeCursor.endsWith("ctx.")) {
        return {
          suggestions: [
            {
              label: "fillRect",
              kind: monaco.languages.CompletionItemKind.Method,
              insertText: "fillRect(${1:x}, ${2:y}, ${3:w}, ${4:h})",
              insertTextRules: monaco.languages.CompletionItemInsertTextRule.InsertAsSnippet,
              range
            },
            {
              label: "strokeRect",
              kind: monaco.languages.CompletionItemKind.Method,
              insertText: "strokeRect(${1:x}, ${2:y}, ${3:w}, ${4:h})",
              insertTextRules: monaco.languages.CompletionItemInsertTextRule.InsertAsSnippet,
              range
            },
            {
              label: "beginPath",
              kind: monaco.languages.CompletionItemKind.Method,
              insertText: "beginPath()",
              range
            },
            {
              label: "moveTo",
              kind: monaco.languages.CompletionItemKind.Method,
              insertText: "moveTo(${1:x}, ${2:y})",
              insertTextRules: monaco.languages.CompletionItemInsertTextRule.InsertAsSnippet,
              range
            },
            {
              label: "lineTo",
              kind: monaco.languages.CompletionItemKind.Method,
              insertText: "lineTo(${1:x}, ${2:y})",
              insertTextRules: monaco.languages.CompletionItemInsertTextRule.InsertAsSnippet,
              range
            },
            {
              label: "stroke",
              kind: monaco.languages.CompletionItemKind.Method,
              insertText: "stroke()",
              range
            },
            {
              label: "fill",
              kind: monaco.languages.CompletionItemKind.Method,
              insertText: "fill()",
              range
            },
            {
              label: "fillStyle",
              kind: monaco.languages.CompletionItemKind.Property,
              insertText: "fillStyle",
              range
            },
            {
              label: "strokeStyle",
              kind: monaco.languages.CompletionItemKind.Property,
              insertText: "strokeStyle",
              range
            }
          ]
        };
      }

      return { suggestions: [] };
    }
  });

  disposables.push(() => provider.dispose());
};

/** 注册文档格式化提供程序 */
const initFormatProvider = () => {
  // 格式化提供程序配置
  const providerConfig = {
    async provideDocumentFormattingEdits(model: monaco.editor.ITextModel) {
      const text = model.getValue();
      try {
        const formatted = await formatJavaScriptCode(text);
        return [
          {
            range: model.getFullModelRange(),
            text: formatted
          }
        ];
      } catch {
        return [];
      }
    }
  };

  // 同时注册 JavaScript 和 TypeScript 格式化器
  const jsProvider = monaco.languages.registerDocumentFormattingEditProvider(
    "javascript",
    providerConfig
  );
  const tsProvider = monaco.languages.registerDocumentFormattingEditProvider(
    "typescript",
    providerConfig
  );

  disposables.push(() => jsProvider.dispose());
  disposables.push(() => tsProvider.dispose());
};

/** JavaScript/TypeScript 代码格式化（使用 prettier） */
const formatJavaScriptCode = async (code: string): Promise<string> => {
  return await prettier.format(code, {
    parser: "typescript",
    plugins: [parserBabel, parserEstree, parserTypeScript],
    printWidth: 180,
    tabWidth: 2,
    useTabs: false,
    semi: true,
    singleQuote: false,
    trailingComma: "none",
    bracketSpacing: true,
    arrowParens: "avoid",
    endOfLine: "lf"
  });
};

/** 初始化编辑器 */
const initEditor = () => {
  if (!editorRef.value) return;

  initTypeDefinitions();
  initTheme();
  initCompletionProvider();
  initFormatProvider();

  editor = monaco.editor.create(editorRef.value, {
    value: props.modelValue,
    language: "javascript",
    theme: "northstarDark",
    automaticLayout: true,
    minimap: { enabled: false },
    scrollBeyondLastLine: false,
    fontSize: 13,
    fontFamily: 'Consolas, Monaco, "Courier New", monospace',
    lineNumbers: "on",
    roundedSelection: false,
    padding: { top: 10, bottom: 10 },
    tabSize: 2,
    insertSpaces: true,
    wordWrap: "on",
    folding: true,
    bracketPairColorization: { enabled: true },
    guides: { bracketPairs: true, indentation: true },
    suggest: {
      showIcons: true,
      showSnippets: true,
      showWords: true,
      quickSuggestions: { other: true, comments: true, strings: true }
    } as any,
    quickSuggestionsDelay: 10,
    snippetSuggestions: "top"
  });

  // 内容变化监听
  editor.onDidChangeModelContent(() => {
    emit("update:modelValue", editor?.getValue() || "");
  });

  // 粘贴事件监听
  editor.onDidPaste(() => {
    emit("paste");
  });

  // 注册自定义快捷键（addCommand 返回命令ID，随 editor.dispose() 自动清理）
  // Ctrl+S 保存
  editor.addCommand(monaco.KeyMod.CtrlCmd | monaco.KeyCode.KeyS, () => {
    emit("save");
  });

  // Ctrl+D 删除当前行（使用 Monaco 内置命令）
  editor.addCommand(monaco.KeyMod.CtrlCmd | monaco.KeyCode.KeyD, () => {
    editor?.trigger("keyboard", "editor.action.deleteLines", null);
  });
};

/** 销毁编辑器 */
const destroyEditor = () => {
  disposables.forEach(fn => fn());
  disposables = [];
  editor?.dispose();
  editor = null;
};

/** 更新编辑器内容 */
const updateContent = (value: string) => {
  if (editor && value !== editor.getValue()) {
    editor.setValue(value);
  }
};

onMounted(initEditor);
onUnmounted(destroyEditor);

watch(() => props.modelValue, updateContent);

defineExpose({
  getEditor: () => editor,
  focus: () => editor?.focus(),
  format: async () => {
    const action = editor?.getAction("editor.action.formatDocument");
    if (action) {
      await action.run();
    }
  }
});
</script>

<template>
  <div ref="editorRef" class="code-editor-wrapper" />
</template>

<style scoped>
.code-editor-wrapper {
  position: relative;
  height: 100%;
  min-height: 300px;
}

.code-editor-wrapper :deep(.monaco-editor) {
  border-radius: 4px;
}

.code-editor-wrapper :deep(.monaco-editor .overflow-guard) {
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
}

.code-editor-wrapper :deep(.monaco-editor-focused .overflow-guard) {
  border-color: var(--el-color-primary);
}
</style>
