<template>
  <div class="knowledge-workspace" :class="{ 'sidebar-closed': !sidebarOpen }" :style="{ '--vault-sidebar-width': sidebarWidth + 'px' }">
    <nav class="vault-ribbon" aria-label="知识库工具">
      <button aria-label="切换文件树" title="切换左侧栏" @click="sidebarOpen = !sidebarOpen"><PanelLeft /></button>
      <button aria-label="搜索知识库" title="搜索文档 · Ctrl K" @click="focusSearch"><Search /></button>
      <button :class="{ active: mode === 'graph' }" aria-label="打开知识图谱" title="查看关系图谱" @click="localGraph = false; changeMode('graph')"><Share /></button>
      <button aria-label="知识库总索引" title="打开总索引" @click="openDocument('index')"><Library /></button>
      <div class="ribbon-spacer" />
      <button aria-label="回收站" title="回收站 · 恢复自建文档" @click="openTrash"><Delete /></button>
      <button aria-label="下载整个知识库" title="下载 Markdown 知识库" @click="downloadVault"><Download /></button>
      <button aria-label="返回工作台" title="返回工作台" @click="returnToWorkbench"><Back /></button>
    </nav>
    <div v-if="sidebarOpen" class="vault-backdrop" @click="sidebarOpen = false" />
    <aside class="vault-sidebar" aria-label="知识库文件树">
      <div class="vault-sidebar-tabs" role="tablist" aria-label="左侧栏">
        <button class="icon-button" role="tab" :aria-selected="sidebarPane === 'files'" aria-label="文件列表" title="文件" @click="sidebarPane = 'files'"><Files /></button>
        <button class="icon-button" role="tab" :aria-selected="sidebarPane === 'search'" aria-label="搜索面板" title="搜索" @click="focusSearch"><Search /></button>
        <button class="icon-button" role="tab" :aria-selected="sidebarPane === 'tags'" aria-label="标签列表" title="标签" @click="sidebarPane = 'tags'"><Tag /></button>
        <button class="icon-button sidebar-collapse" aria-label="收起左侧栏" title="收起左侧栏" @click="sidebarOpen = false"><PanelLeft /></button>
      </div>
      <template v-if="sidebarPane === 'files'">
        <div class="vault-file-actions">
          <button class="icon-button" aria-label="新建 Markdown 文档" title="新建文档 · Ctrl N" :disabled="mutating" @click="showCreate('note')"><FilePenLine /></button>
          <button class="icon-button" aria-label="新建文件夹" title="新建文件夹 · Ctrl Shift N" :disabled="mutating" @click="showCreate('folder')"><FolderPlus /></button>
          <el-dropdown trigger="click" @command="startCompose"><button class="icon-button" aria-label="蒸馏新的 Skill" title="蒸馏新的 Skill"><MagicStick /></button><template #dropdown><el-dropdown-menu><el-dropdown-item command="creator">博主一键蒸馏</el-dropdown-item><el-dropdown-item command="track">赛道蒸馏</el-dropdown-item><el-dropdown-item command="fusion">自由融合</el-dropdown-item></el-dropdown-menu></template></el-dropdown>
          <button class="icon-button" aria-label="刷新知识库" title="同步文档" :disabled="syncing" @click="refresh(true)"><Refresh :class="{ spinning: syncing }" /></button>
          <el-dropdown trigger="click" @command="sortOrder = $event"><button class="icon-button" aria-label="文件排序" title="更改排序"><ArrowUpNarrowWide /></button><template #dropdown><el-dropdown-menu><el-dropdown-item command="name">{{ sortOrder === 'name' ? '✓ ' : '' }}文件名（A → Z）</el-dropdown-item><el-dropdown-item command="updated">{{ sortOrder === 'updated' ? '✓ ' : '' }}修改时间（新 → 旧）</el-dropdown-item></el-dropdown-menu></template></el-dropdown>
          <button class="icon-button" aria-label="定位当前文档" title="定位当前文档" @click="reveal(activeKey)"><LocateFixed /></button>
          <button class="icon-button" aria-label="折叠全部文件夹" title="折叠全部" @click="expanded = new Set()"><Fold /></button>
        </div>
        <div ref="treeScroll" class="vault-tree-scroll" @contextmenu.prevent="openContext({ node: null, event: $event })" @dragover.prevent="rootDragOver" @drop.prevent="dropOnRoot">
          <button class="vault-root-folder" :class="{ 'is-drop-target': draggedKey && dropTargetKey === '' }" aria-label="知识库根目录" @click="treeSelection = ''" @contextmenu.prevent.stop="openContext({ node: null, event: $event })"><ChevronDown /><span>{{ draggedKey && dropTargetKey === '' ? '移动到知识库根目录' : '知识库' }}</span></button>
          <ul class="vault-file-tree" role="tree" aria-label="Markdown 文件"><KnowledgeTreeNode v-for="node in tree" :key="node.key" :node="node" :selected="treeSelection ?? activeKey" :expanded="expanded" :dragged-key="draggedKey" :drop-target-key="dropTargetKey" @open="openDocument" @select="treeSelection = $event" @toggle="toggleFolder" @context-menu="openContext" @rename="showRename" @drag-start="startTreeDrag" @drag-end="endTreeDrag" @drag-over="treeDragOver" @drop="dropOnNode" /></ul>
          <p v-if="!tree.length" class="tree-message">在此新建文档或文件夹</p>
        </div>
      </template>
      <template v-else-if="sidebarPane === 'search'">
        <div class="vault-search"><Search /><input ref="searchInput" v-model="query" aria-label="搜索知识库文档" placeholder="搜索…" maxlength="500" /><button v-if="query" class="icon-button" aria-label="清空搜索" @click="query = ''"><Close /></button></div>
        <div class="vault-search-caption">{{ query ? searchResults.length + ' 个匹配文档' : '搜索文档、正文和标签' }}<kbd>Ctrl K</kbd></div>
        <div class="vault-tree-scroll"><p v-if="searching" class="tree-message">正在搜索…</p><button v-for="result in searchResults" :key="result.document.key" class="vault-search-result" :class="{ active: activeKey === result.document.key }" @click="openDocument(result.document.key)"><span><ChevronRight /><strong>{{ result.document.title }}</strong></span><p>{{ result.excerpt }}</p><em>{{ result.document.path.replace(/--[tcsv]\d+/g, '') }}</em></button><div v-if="query && !searching && !searchResults.length" class="tree-message">未找到匹配结果</div></div>
      </template>
      <div v-else class="vault-tree-scroll vault-tag-list"><button v-for="tag in allTags" :key="tag.name" @click="searchForTag(tag.name)"><Tag /><span>{{ tag.name }}</span><small>{{ tag.count }}</small></button><p v-if="!allTags.length" class="tree-message">暂无标签</p></div>
      <div class="vault-profile"><el-dropdown trigger="click" @command="vaultCommand"><button class="vault-profile-name" aria-label="知识库操作"><ChevronsUpDown /><span>知识库</span><ChevronDown /></button><template #dropdown><el-dropdown-menu><el-dropdown-item command="index">打开总索引</el-dropdown-item><el-dropdown-item command="sync">同步 Markdown 文档</el-dropdown-item><el-dropdown-item command="export">导出 Markdown 知识库</el-dropdown-item></el-dropdown-menu></template></el-dropdown><span class="vault-profile-count" :title="skillCount + ' 份 Skill · ' + analysisCount + ' 份分析'">{{ documents.length }} 篇</span></div>
    </aside>
    <div v-if="sidebarOpen" class="vault-resizer" role="separator" aria-label="调整文件树宽度" aria-orientation="vertical" :aria-valuenow="sidebarWidth" aria-valuemin="220" aria-valuemax="420" :aria-valuetext="sidebarWidth + ' 像素'" tabindex="0" @pointerdown.prevent="startResize" @keydown.left.prevent="sidebarWidth = Math.max(220, sidebarWidth - 16)" @keydown.right.prevent="sidebarWidth = Math.min(420, sidebarWidth + 16)" />

    <main class="vault-main" aria-label="文档工作区">
      <div class="vault-topbar">
        <div ref="tabStrip" class="vault-tabs" role="tablist" aria-label="已打开的文档">
          <div v-for="tab in openedDocuments" :key="tab.key" class="vault-tab-wrap" :class="{ selected: mode !== 'graph' && tab.key === activeKey }"><button role="tab" :aria-selected="mode !== 'graph' && tab.key === activeKey" :title="tab.path" class="vault-tab" @click="openDocument(tab.key)"><Document /><span>{{ tab.key === 'index' ? 'index' : tab.title }}</span></button><button class="tab-close" :aria-label="'关闭 ' + tab.title" @click="closeTab(tab.key)"><Close /></button></div>
          <div v-if="graphTabOpen" class="vault-tab-wrap graph-tab" :class="{ selected: mode === 'graph' }"><button role="tab" :aria-selected="mode === 'graph'" class="vault-tab" @click="changeMode('graph')"><Share /><span>关系图谱</span></button><button class="tab-close" aria-label="关闭关系图谱标签" @click="closeGraphTab"><Close /></button></div>
          <button class="icon-button tab-home" aria-label="新建文档标签" title="新建 Markdown 文档" :disabled="mutating" @click="showCreate('note')"><Plus /></button>
        </div>
        <button class="vault-return-button" @click="returnToWorkbench"><Back /><span>返回工作台</span></button>
      </div>
      <div class="vault-document-toolbar">
        <div class="vault-history"><button class="icon-button" aria-label="后退到上一篇文档" :disabled="historyIndex <= 0" @click="navigateHistory(-1)"><ChevronLeft /></button><button class="icon-button" aria-label="前进到下一篇文档" :disabled="historyIndex >= documentHistory.length - 1" @click="navigateHistory(1)"><ChevronRight /></button></div>
        <div class="vault-breadcrumb"><span v-if="mode === 'graph'" class="current">{{ localGraph ? '局部关系图谱' : '关系图谱' }}</span><template v-else><span v-for="(part, i) in breadcrumbs" :key="i" :class="{ current: i === breadcrumbs.length - 1 }">{{ part }}<ChevronRight v-if="i < breadcrumbs.length - 1" /></span></template></div>
        <div class="vault-document-controls">
          <template v-if="mode === 'graph'"><button :class="{ selected: !localGraph }" @click="localGraph = false">全部</button><button :class="{ selected: localGraph }" :disabled="!detail || detail.document.kind === 'index'" @click="localGraph = true">当前文档</button></template>
          <template v-else-if="editing"><button @click="cancelEdit">取消</button><button class="primary-text" :disabled="saving" @click="saveEdit">{{ saving ? '保存中…' : '保存' }}</button></template>
          <template v-else><button class="icon-button" :class="{ selected: mode === 'read' }" aria-label="阅读视图" title="阅读视图" @click="changeMode('read')"><BookOpen /></button><button class="icon-button" :class="{ selected: mode === 'source' }" aria-label="Markdown 源码" title="Markdown 源码" @click="changeMode('source')"><Braces /></button><button v-if="detail?.document.editable" class="icon-button" aria-label="编辑文档" title="编辑文档" @click="beginEdit"><Pencil /></button><el-dropdown trigger="click" @command="documentCommand"><button class="icon-button" aria-label="文档更多操作" title="更多操作" :disabled="!detail"><MoreHorizontal /></button><template #dropdown><el-dropdown-menu><el-dropdown-item command="rename" :disabled="detail?.document.movable === false">重命名</el-dropdown-item><el-dropdown-item command="move" :disabled="detail?.document.movable === false">移动到…</el-dropdown-item><el-dropdown-item command="copy" divided>复制 Markdown</el-dropdown-item><el-dropdown-item command="download">下载当前 .md</el-dropdown-item><el-dropdown-item command="graph">打开局部关系图谱</el-dropdown-item></el-dropdown-menu></template></el-dropdown></template>
          <button v-if="mode !== 'graph'" class="icon-button outline-toggle" :class="{ selected: inspectorOpen }" aria-label="切换大纲与关联" title="切换右侧栏" @click="inspectorOpen = !inspectorOpen"><PanelRight /></button>
        </div>
      </div>
      <div v-if="editing && saveConflict" class="vault-editor-conflict"><span>文档已有新版本，你的修改尚未保存。</span><button @click="copyDraft">复制我的修改</button><button @click="reloadEditor">重新读取</button></div>
      <div v-if="error" class="vault-error"><Warning /><h2>暂时无法读取知识库</h2><p>{{ error }}</p><button @click="refresh(true)">重新加载</button></div>
      <div v-else-if="loading" class="vault-loading"><Loading class="spinning" /><span>{{ detail ? '正在读取文档…' : '正在整理文档与索引…' }}</span></div>
      <KnowledgeGraph v-if="graphTabOpen" v-show="mode === 'graph' && !loading && !error" :nodes="graphNodes" :edges="graphEdges" :active-key="activeKey" :focus-key="localGraph ? activeKey : ''" @open="openDocument" @stats="graphStats = $event" />
      <div v-if="!error && !loading && mode !== 'graph' && detail && editing" class="vault-editor"><div class="vault-editor-properties"><label>文档名称<input v-model="editForm.name" aria-label="文档名称" maxlength="120" :readonly="detail.document.movable === false" /></label><label>简介<input v-model="editForm.description" aria-label="文档简介" maxlength="2000000" /></label><label>标签<input v-model="editForm.tags" aria-label="文档标签" placeholder="用逗号分隔" /></label></div><p v-if="!['skill', 'analysis', 'note'].includes(detail.document.kind)" class="vault-index-hint">在这里编辑索引的补充说明，文档列表和来源链接会继续自动更新。</p><div class="editor-label">MARKDOWN <span>Ctrl S 保存 · 支持 [[文档名称]] 双向链接</span></div><textarea v-model="editForm.content" aria-label="Markdown 正文" spellcheck="false" @keydown.tab.prevent="insertTab" /></div>
      <div v-else-if="!error && !loading && detail && mode === 'source'" class="vault-source" aria-label="Markdown 源码"><div v-for="(line, i) in sourceLines" :key="i" class="source-line"><span class="source-line-number">{{ i + 1 }}</span><code>{{ line || ' ' }}</code></div></div>
      <div v-else-if="!error && !loading && detail && mode === 'read'" ref="documentScroll" class="vault-document-scroll" @click="handleMarkdownClick"><article class="vault-document">
        <h1 :id="titleIsBodyHeading ? rendered.outline[0]?.id : undefined" class="vault-inline-title">{{ inlineTitle }}</h1>
        <details class="vault-properties"><summary><ChevronRight />属性</summary><div class="vault-property-row"><Tag /><span>类型</span><strong>{{ kindLabels[detail.document.kind] }}</strong></div><div v-if="detail.document.tags?.length" class="vault-property-row"><Tag /><span>标签</span><div class="vault-tags"><button v-for="tag in detail.document.tags" :key="tag" @click="searchForTag(tag)">{{ tag }}</button></div></div><div v-if="detail.document.updatedAt" class="vault-property-row"><Calendar /><span>修改时间</span><strong>{{ formatDate(detail.document.updatedAt) }}</strong></div></details>
        <details v-if="detail.document.kind === 'analysis' && detail.document.aliases?.length" class="vault-original-caption"><summary>查看完整原始文案 · {{ Array.from(detail.document.aliases[0]).length }} 字</summary><p>{{ detail.document.aliases[0] }}</p></details>
        <div class="vault-markdown" v-html="documentHtml" /><div v-if="detail.document.kind === 'skill'" class="vault-skill-actions"><button @click="composeCurrent"><Connection />继续蒸馏</button><button @click="createFromCurrent"><MagicStick />用它创作</button><button class="danger-action" @click="removeCurrent"><Delete />删除文档</button></div>
      </article></div>
      <div v-else-if="!error && !loading && mode !== 'graph'" class="vault-loading">从左侧选择一个 Markdown 文档</div>
      <footer class="vault-status"><span :title="syncWarning"><Warning v-if="syncWarning" /><CircleCheck v-else />{{ syncWarning ? '同步暂时失败，请刷新重试' : syncing ? '正在同步…' : '自动归档已开启' }}</span><div><span v-if="mode === 'graph'">{{ graphStats.nodes }} 个节点 · {{ graphStats.edges }} 条连线</span><template v-else-if="detail"><span>{{ incoming.length }} 个反向链接</span><span>{{ characterCount.toLocaleString() }} 字</span></template><span class="status-desktop">{{ documents.length }} 个文件</span></div></footer>
    </main>

    <aside v-if="inspectorOpen && detail && mode !== 'graph'" class="vault-inspector" aria-label="文档大纲与关联">
      <div class="vault-inspector-tabs" role="tablist" aria-label="右侧栏"><button class="icon-button" role="tab" :aria-selected="inspectorTab === 'outline'" aria-label="大纲面板" title="大纲" @click="inspectorTab = 'outline'"><ListTree /></button><button class="icon-button" role="tab" :aria-selected="inspectorTab === 'links'" aria-label="链接面板" title="反向链接" @click="inspectorTab = 'links'"><Link /></button><button class="icon-button inspector-close" aria-label="关闭大纲" title="关闭右侧栏" @click="inspectorOpen = false"><PanelRight /></button></div>
      <template v-if="inspectorTab === 'outline'"><div class="inspector-title">大纲</div><div class="vault-outline"><button v-for="heading in rendered.outline" :key="heading.id" :class="{ 'outline-h1': heading.level === 1 }" :style="{ paddingLeft: (12 + Math.max(0, heading.level - 1) * 16) + 'px' }" :title="heading.title" @click="scrollToHeading(heading.id)"><ChevronRight v-if="heading.level === 1" />{{ heading.title }}</button><p v-if="!rendered.outline.length">正文暂无标题</p></div></template>
      <template v-else><details class="inspector-section" open><summary><ChevronRight />反向链接<span>{{ incoming.length }}</span></summary><button v-for="item in incoming" :key="item.document.key + '-' + item.type" class="vault-relation" @click="openDocument(item.document.key)"><span>{{ item.document.title }}<small>{{ item.type === 'belongs_to' ? '收录于此' : '引用了当前文档' }}</small></span></button><p v-if="!incoming.length" class="inspector-empty">没有已链接的提及</p></details><details class="inspector-section" open><summary><ChevronRight />出链<span>{{ outgoing.length }}</span></summary><button v-for="item in outgoing" :key="item.document.key + '-' + item.type" class="vault-relation" @click="openDocument(item.document.key)"><span>{{ item.document.title }}<small>{{ edgeLabels[item.type] }}</small></span></button><p v-if="!outgoing.length" class="inspector-empty">没有出链</p></details></template>
      <button class="vault-local-graph" @click="localGraph = detail.document.kind !== 'index'; changeMode('graph')"><Share />打开局部关系图谱</button>
    </aside>
    <Teleport to="body"><div v-if="context.visible" class="vault-context-menu" role="menu" :aria-label="context.node ? '文件操作' : '知识库操作'" :style="{ left: context.x + 'px', top: context.y + 'px' }" @keydown.esc="closeContext"><button role="menuitem" :disabled="mutating" @click="showCreate('note', contextParent())"><FilePenLine />新建 Markdown 文档</button><button role="menuitem" :disabled="mutating" @click="showCreate('folder', contextParent())"><FolderPlus />新建文件夹</button><template v-if="context.node"><hr /><button v-if="!context.node.folder" role="menuitem" :disabled="mutating" @click="editNode(context.node)"><Pencil />编辑文档</button><button role="menuitem" :disabled="mutating || context.node.document?.movable === false" @click="showRename(context.node)"><PencilLine />重命名<kbd>F2</kbd></button><button role="menuitem" :disabled="mutating || context.node.document?.movable === false" @click="showMove(context.node)"><FolderInput />移动到…</button><button v-if="context.node.document?.kind === 'note' || context.node.folder && context.node.key.startsWith('folder-')" role="menuitem" :disabled="mutating" @click="trashNode(context.node)"><Delete />移到回收站</button></template></div></Teleport>
    <el-dialog align-center append-to-body v-model="entryDialog.visible" :title="entryDialog.title" width="420px" class="vault-entry-dialog" :close-on-click-modal="false" @opened="focusEntryName" @closed="entryDialog.error = ''">
      <form @submit.prevent="submitEntryDialog"><p class="vault-entry-location">{{ entryDialog.operation === 'rename' ? '当前位置' : '创建位置' }}：{{ entryDialog.parentPath || '知识库根目录' }}</p><label class="vault-name-label">名称<input ref="entryNameInput" v-model="entryDialog.name" aria-label="文件或文件夹名称" maxlength="123" autocomplete="off" :disabled="mutating" /></label><p v-if="entryDialog.kind === 'note'" class="vault-entry-help">文档会以 .md 格式保存</p><p v-if="entryDialog.error" class="vault-entry-error" role="alert">{{ entryDialog.error }}</p></form>
      <template #footer><el-button :disabled="mutating" @click="entryDialog.visible = false">取消</el-button><el-button type="primary" :loading="mutating" :disabled="!entryDialog.name.trim()" @click="submitEntryDialog">{{ entryDialog.operation === 'rename' ? '重命名' : '创建' }}</el-button></template>
    </el-dialog>
    <el-dialog align-center append-to-body v-model="moveDialog.visible" title="移动到…" width="440px" class="vault-entry-dialog" :close-on-click-modal="false"><p class="vault-entry-location">移动「{{ moveDialog.node?.label.replace(/\.md$/i, '') }}」</p><label class="vault-name-label">目标文件夹<select v-model="moveDialog.parentKey" aria-label="目标文件夹" :disabled="mutating"><option value="">知识库根目录</option><option v-for="folder in moveTargets" :key="folder.key" :value="folder.key">{{ folder.path.replace(/--[tc]\d+(?=\/|$)/g, '') }}</option></select></label><p v-if="moveDialog.error" class="vault-entry-error" role="alert">{{ moveDialog.error }}</p><template #footer><el-button :disabled="mutating" @click="moveDialog.visible = false">取消</el-button><el-button type="primary" :loading="mutating" @click="submitMove">移动</el-button></template></el-dialog>
    <SkillComposeDialog ref="composeDialog" @submitted="refresh()" /><CreateDialog ref="createDialog" />
    <el-dialog align-center append-to-body v-model="trashDialog.visible" title="回收站" width="620px" class="vault-entry-dialog" :close-on-click-modal="false" :close-on-press-escape="!mutating" :show-close="!mutating"><p class="vault-entry-location">自建文档和文件夹保留在这里，可以恢复到原目录。</p><p v-if="trashDialog.loading" class="tree-message">正在读取…</p><div v-else class="vault-trash-list"><div v-for="item in trashDialog.items" :key="item.key" class="vault-trash-row"><Files v-if="item.kind === 'folder'" /><Document v-else /><div><strong>{{ item.title }}</strong><small>{{ item.path }}</small></div><el-button size="small" :disabled="mutating" :aria-label="'恢复 ' + item.title" @click="restoreTrashItem(item)">恢复</el-button></div><p v-if="!trashDialog.items.length" class="tree-message">回收站为空</p></div><p v-if="trashDialog.error" class="vault-entry-error" role="alert">{{ trashDialog.error }}</p><template #footer><el-button :disabled="mutating" @click="trashDialog.visible = false">关闭</el-button></template></el-dialog>
  </div>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { onBeforeRouteLeave, onBeforeRouteUpdate, useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { PanelLeft, PanelRight, Files, Search, Network as Share, Download, ChevronRight, ChevronLeft, ChevronDown, ChevronsUpDown, ChevronsDownUp as Fold, ArrowUpNarrowWide, LocateFixed, ListTree, Link, Braces, Pencil, BookOpen, MoreHorizontal, FilePenLine, Sparkles as MagicStick, Library, FileText as Document, X as Close, Plus, ArrowLeft as Back, RefreshCw as Refresh, CircleCheck, TriangleAlert as Warning, LoaderCircle as Loading, Calendar, Combine as Connection, Trash2 as Delete, Tag } from '@lucide/vue'
import { knowledgeApi, skillApi } from '@/api'
import { FolderPlus, FolderInput, PencilLine } from '@lucide/vue'
import { skillScope, parseTags } from '@/utils/dict'
import { buildFileTree, edgeLabels, kindLabels, renderKnowledgeMarkdown } from '@/utils/knowledgeMarkdown'
import KnowledgeTreeNode from '@/components/KnowledgeTreeNode.vue'
import KnowledgeGraph from '@/components/KnowledgeGraph.vue'
import SkillComposeDialog from '@/components/SkillComposeDialog.vue'
import CreateDialog from '@/components/CreateDialog.vue'

const route = useRoute(), router = useRouter()
const snapshot = ref({ documents: [], edges: [] }), detail = ref(null), loading = ref(true), syncing = ref(false), error = ref('')
const syncWarning = ref('')
const query = ref(''), searchResults = ref([]), searching = ref(false), searchInput = ref(), documentScroll = ref()
const tabStrip = ref()
const treeScroll = ref(), treeSelection = ref(null), mutating = ref(false), entryNameInput = ref()
const draggedKey = ref(''), dropTargetKey = ref(null)
const context = reactive({ visible: false, node: null, x: 0, y: 0 })
const entryDialog = reactive({ visible: false, title: '', operation: 'create', kind: 'note', name: '', parentKey: '', parentPath: '', key: '', error: '' })
const moveDialog = reactive({ visible: false, node: null, parentKey: '', error: '' })
const trashDialog = reactive({ visible: false, loading: false, items: [], error: '' })
let workspaceSequence = 0, dragExpandTimer, dragExpandKey = ''
const sidebarOpen = ref(window.innerWidth >= 800), inspectorOpen = ref(true), sidebarWidth = ref(300), expanded = ref(new Set())
const sidebarPane = ref('files'), inspectorTab = ref('outline'), sortOrder = ref('name')
const mode = ref(route.query.view === 'graph' ? 'graph' : 'read'), localGraph = ref(false), openedKeys = ref(['index'])
const graphTabOpen = ref(mode.value === 'graph')
const documentHistory = ref([route.params.documentId || 'index']), historyIndex = ref(0)
const graphStats = ref({ nodes: 0, edges: 0 })
const editVersion = ref('')
const saveConflict = ref(false)
const editing = ref(false), saving = ref(false), editForm = reactive({ name: '', description: '', tags: '', content: '' })
const composeDialog = ref(), createDialog = ref()
let timer, searchTimer, documentSequence = 0, searchSequence = 0, resizeCleanup
try { const stored = JSON.parse(localStorage.getItem('knowledge-workspace') || '{}'); if (Array.isArray(stored.tabs)) openedKeys.value = stored.tabs.filter(k => typeof k === 'string').slice(-12); if (stored.sidebarWidth) sidebarWidth.value = Math.min(420, Math.max(220, stored.sidebarWidth)) } catch { /* Use defaults when stored state is unavailable. */ }
const documents = computed(() => snapshot.value.documents || []), activeKey = computed(() => route.params.documentId || 'index')
const documentMap = computed(() => new Map(documents.value.map(d => [d.key, d])))
const folders = computed(() => snapshot.value.folders || [])
const folderMap = computed(() => new Map(folders.value.map(f => [f.key, f])))
const folderKeysByPath = computed(() => new Map(folders.value.map(f => [f.path, f.key])))
const tree = computed(() => {
  const sort = nodes => nodes.sort((a, b) => Number(b.folder) - Number(a.folder) || (sortOrder.value === 'updated' && !a.folder ? (b.document?.updatedAt || '').localeCompare(a.document?.updatedAt || '') : a.label.localeCompare(b.label, 'zh-CN', { numeric: true }))).map(n => n.folder ? { ...n, children: sort(n.children) } : n)
  return sort(buildFileTree(documents.value, '', folders.value))
})
const nodeMap = computed(() => { const nodes = new Map(); function visit(list) { list.forEach(n => { nodes.set(n.key, n); if (n.folder) visit(n.children) }) }; visit(tree.value); return nodes })
const selectedParent = computed(() => { const key = treeSelection.value ?? activeKey.value; if (!key) return ''; const n = nodeMap.value.get(key); return n?.folder ? n.key : folderKeysByPath.value.get(parentPath(n?.path || detail.value?.document.path || '')) || '' })
const moveTargets = computed(() => folders.value.filter(f => !moveDialog.node?.folder || !isWithin(f.path, moveDialog.node.path)).sort((a, b) => a.path.localeCompare(b.path, 'zh-CN')))
const allTags = computed(() => { const counts = new Map(); documents.value.forEach(d => (d.tags || []).forEach(t => counts.set(t, (counts.get(t) || 0) + 1))); return [...counts].map(([name, count]) => ({ name, count })).sort((a, b) => b.count - a.count || a.name.localeCompare(b.name, 'zh-CN')) })
const openedDocuments = computed(() => openedKeys.value.map(key => documentMap.value.get(key)).filter(Boolean))
const rendered = computed(() => renderKnowledgeMarkdown(detail.value?.content || '', documents.value, detail.value?.document.path || 'index.md'))
const inlineTitle = computed(() => detail.value?.document.title || '')
const titleIsBodyHeading = computed(() => rendered.value.outline[0]?.level === 1 && [inlineTitle.value, '【' + inlineTitle.value + '】', '[' + inlineTitle.value + ']'].includes(rendered.value.outline[0]?.title))
const documentHtml = computed(() => titleIsBodyHeading.value ? rendered.value.html.replace(/^<h1\b[^>]*>[\s\S]*?<\/h1>\s*/, '') : rendered.value.html)
const sourceLines = computed(() => (detail.value?.markdown || '').split('\n'))
const characterCount = computed(() => (editing.value ? editForm.content : detail.value?.content || '').replace(/\s/g, '').length)
const skillCount = computed(() => documents.value.filter(d => d.kind === 'skill').length), analysisCount = computed(() => documents.value.filter(d => d.kind === 'analysis').length)
const breadcrumbs = computed(() => {
  const parts = (detail.value?.document.path || 'index.md').split('/')
  return parts.map((p, i) => i === parts.length - 1 && p !== 'index.md' ? detail.value.document.title : p.replace(/--[tcsv]\d+(?=\.md$|$)/, '').replace(/\.md$/, ''))
})
const outgoing = computed(() => (snapshot.value.edges || []).filter(e => e.source === activeKey.value).map(e => ({ document: documentMap.value.get(e.target), type: e.type })).filter(e => e.document))
const incoming = computed(() => (snapshot.value.edges || []).filter(e => e.target === activeKey.value).map(e => ({ document: documentMap.value.get(e.source), type: e.type })).filter(e => e.document))
const graphNodes = computed(() => {
  let nodes = documents.value
  if (localGraph.value) { const keys = new Set([activeKey.value]); (snapshot.value.edges || []).forEach(e => { if (e.source === activeKey.value || e.target === activeKey.value) { keys.add(e.source); keys.add(e.target) } }); nodes = nodes.filter(n => keys.has(n.key)) }
  return nodes
})
const graphEdges = computed(() => { const keys = new Set(graphNodes.value.map(n => n.key)); return (snapshot.value.edges || []).filter(e => keys.has(e.source) && keys.has(e.target)) })
const dirty = computed(() => editing.value && detail.value && (editForm.name !== detail.value.document.title || editForm.description !== (detail.value.document.description || '') || editForm.tags !== detail.value.document.tags.join(', ') || editForm.content !== detail.value.editableContent))

function remember() { try { localStorage.setItem('knowledge-workspace', JSON.stringify({ tabs: openedKeys.value, sidebarWidth: sidebarWidth.value })) } catch { /* Browser storage may be disabled. */ } }
function returnToWorkbench() {
  let path = '/home'
  try {
    const previous = sessionStorage.getItem('knowledge-return-path')
    if (previous?.startsWith('/') && !previous.startsWith('//')) {
      const target = router.resolve(previous)
      if (target.matched.length && !target.meta.fullscreen) path = previous
    }
  } catch { /* Direct links and disabled storage return to the default workbench. */ }
  router.push(path)
}
function parentPath(path) { return path.includes('/') ? path.slice(0, path.lastIndexOf('/')) : '' }
async function openTrash() { closeContext(); trashDialog.visible = true; trashDialog.loading = true; trashDialog.error = ''; try { trashDialog.items = await knowledgeApi.trashList() } catch (e) { trashDialog.error = e.message } finally { trashDialog.loading = false } }
async function trashNode(node) {
  closeContext(); if (!node || mutating.value || !(await allowDiscard())) return
  editing.value = false; mutating.value = true; ++workspaceSequence
  try {
    const result = await knowledgeApi.trash(node.key, { revision: snapshot.value.revision }); snapshot.value = result.snapshot
    openedKeys.value = openedKeys.value.filter(key => documentMap.value.has(key))
    if (!documentMap.value.has(activeKey.value)) { await openDocument('index'); await loadDocument() } else await acceptMutation(result)
    treeSelection.value = activeKey.value; ElMessage.success('已移到回收站，可从左下角恢复')
  } catch (e) { await recoverDirectoryConflict(e) } finally { mutating.value = false }
}
async function restoreTrashItem(item) {
  if (mutating.value || !(await allowDiscard())) return
  editing.value = false; mutating.value = true; ++workspaceSequence; trashDialog.error = ''
  try { const result = await knowledgeApi.restore(item.key, { revision: snapshot.value.revision }); await acceptMutation(result); trashDialog.items = await knowledgeApi.trashList(); ElMessage.success('已恢复到原目录') }
  catch (e) { trashDialog.error = e.message; await recoverDirectoryConflict(e) } finally { mutating.value = false }
}
function isWithin(path, directory) { return path.toLocaleLowerCase() === directory.toLocaleLowerCase() || path.toLocaleLowerCase().startsWith(directory.toLocaleLowerCase() + '/') }
function closeContext() { context.visible = false }
function closeContextOutside(event) { if (!event.target?.closest?.('.vault-context-menu')) closeContext() }
function openContext({ node, event }) { treeSelection.value = node?.key || ''; Object.assign(context, { visible: true, node, x: Math.max(8, Math.min(event.clientX, window.innerWidth - 238)), y: Math.max(8, Math.min(event.clientY, window.innerHeight - (node ? 215 : 90))) }) }
function contextParent() { return context.node?.folder ? context.node.key : folderKeysByPath.value.get(parentPath(context.node?.path || '')) || '' }
function defaultEntryName(kind, parentKey) {
  const parent = folderMap.value.get(parentKey)?.path || '', base = kind === 'folder' ? '新建文件夹' : '未命名'
  const occupied = new Set([...folders.value.map(f => f.path), ...documents.value.map(d => d.path)].map(p => p.toLocaleLowerCase()))
  for (let i = 1; i < 10000; i++) { const name = base + (i === 1 ? '' : ' ' + i), path = (parent ? parent + '/' : '') + name + (kind === 'note' ? '.md' : ''); if (!occupied.has(path.toLocaleLowerCase())) return name }
  return base + ' ' + Date.now()
}
function showCreate(kind, parentKey = selectedParent.value) {
  closeContext(); if (mutating.value) return
  Object.assign(entryDialog, { visible: true, operation: 'create', kind, title: kind === 'folder' ? '新建文件夹' : '新建 Markdown 文档', key: '', parentKey, parentPath: folderMap.value.get(parentKey)?.path || '', name: defaultEntryName(kind, parentKey), error: '' })
}
function showRename(node) {
  closeContext(); if (!node || mutating.value || node.document?.movable === false) return
  Object.assign(entryDialog, { visible: true, operation: 'rename', kind: node.folder ? 'folder' : 'note', title: node.folder ? '重命名文件夹' : '重命名文档', key: node.key, parentKey: '', parentPath: parentPath(node.path), name: node.folder ? node.label : node.document.title, error: '' })
}
function focusEntryName() { entryNameInput.value?.focus(); entryNameInput.value?.select() }
async function acceptMutation(result, reload = true) {
  snapshot.value = result.snapshot; error.value = ''; syncWarning.value = ''
  if (query.value.trim()) search(query.value)
  if (reload && documentMap.value.has(activeKey.value)) await loadDocument()
  reveal(activeKey.value); remember()
}
async function submitEntryDialog() {
  if (!entryDialog.visible || mutating.value || !entryDialog.name.trim() || !(await allowDiscard())) return
  mutating.value = true; editing.value = false; ++workspaceSequence; entryDialog.error = ''
  try {
    const creatingNote = entryDialog.operation === 'create' && entryDialog.kind === 'note'
    const result = entryDialog.operation === 'rename'
      ? await knowledgeApi.rename(entryDialog.key, { name: entryDialog.name.trim(), revision: snapshot.value.revision })
      : await knowledgeApi[entryDialog.kind === 'folder' ? 'createFolder' : 'createDocument']({ name: entryDialog.name.trim(), parentKey: entryDialog.parentKey, revision: snapshot.value.revision })
    await acceptMutation(result, !creatingNote); entryDialog.visible = false; sidebarPane.value = 'files'; treeSelection.value = result.key
    if (creatingNote) { await openDocument(result.key); await loadDocument(); beginEdit(true) }
    else { reveal(result.key); if (folderMap.value.has(result.key)) toggleFolder(result.key, true) }
    ElMessage.success(entryDialog.operation === 'rename' ? '已重命名，文档链接已更新' : creatingNote ? '文档已创建，可以直接编辑' : '文件夹已创建')
  } catch (e) { entryDialog.error = e.message || '操作失败，请重试'; await recoverDirectoryConflict(e); entryDialog.parentPath = folderMap.value.get(entryDialog.parentKey)?.path || entryDialog.parentPath }
  finally { mutating.value = false }
}
async function editNode(node) { closeContext(); if (!node || node.folder) return; if (await openDocument(node.key)) { await loadDocument(); beginEdit() } }
function showMove(node) { closeContext(); if (!node || mutating.value || node.document?.movable === false) return; Object.assign(moveDialog, { visible: true, node, parentKey: folderKeysByPath.value.get(parentPath(node.path)) || '', error: '' }) }
function validMove(node, parentKey) {
  if (!node || node.document?.movable === false) return false
  const destination = folderMap.value.get(parentKey)?.path || ''
  return parentPath(node.path) !== destination && (!node.folder || !isWithin(destination, node.path))
}
async function moveEntry(node, parentKey) {
  if (!validMove(node, parentKey) || mutating.value || !(await allowDiscard())) return false
  mutating.value = true; editing.value = false; ++workspaceSequence
  try {
    const result = await knowledgeApi.move(node.key, { parentKey, revision: snapshot.value.revision }); await acceptMutation(result)
    treeSelection.value = node.key; if (parentKey) toggleFolder(parentKey, true); reveal(node.key)
    ElMessage.success('已移动，文档链接已更新'); return true
  } catch (e) { await recoverDirectoryConflict(e); throw e } finally { mutating.value = false }
}
async function recoverDirectoryConflict(error) { if (error.message?.includes('目录已更新')) { try { snapshot.value = await knowledgeApi.snapshot(true) } catch { /* Keep the previous tree if the refresh also fails. */ } } }
async function submitMove() {
  if (!moveDialog.visible || mutating.value) return
  moveDialog.error = ''; if (!validMove(moveDialog.node, moveDialog.parentKey)) { moveDialog.error = '请选择其他文件夹'; return }
  try { if (await moveEntry(moveDialog.node, moveDialog.parentKey)) moveDialog.visible = false } catch (e) { moveDialog.error = e.message || '移动失败，请重试' }
}
function startTreeDrag({ node, event }) {
  closeContext(); if (mutating.value || node.document?.movable === false) { event.preventDefault(); return }
  draggedKey.value = node.key; event.dataTransfer.effectAllowed = 'move'; event.dataTransfer.setData('application/x-zhishiku-entry', node.key); event.dataTransfer.setData('text/plain', node.key)
}
function endTreeDrag() { draggedKey.value = ''; dropTargetKey.value = null; clearTimeout(dragExpandTimer); dragExpandKey = '' }
function dropParent(node) { return node?.folder ? node.key : folderKeysByPath.value.get(parentPath(node?.path || '')) || '' }
function treeDragOver({ node, event }) {
  const parentKey = dropParent(node), allowed = draggedKey.value && validMove(nodeMap.value.get(draggedKey.value), parentKey)
  if (event.dataTransfer) event.dataTransfer.dropEffect = allowed ? 'move' : 'none'
  dropTargetKey.value = allowed ? parentKey : null
  if (allowed && node.folder && !expanded.value.has(node.key) && dragExpandKey !== node.key) {
    clearTimeout(dragExpandTimer); dragExpandKey = node.key; dragExpandTimer = setTimeout(() => { if (dropTargetKey.value === node.key) toggleFolder(node.key, true) }, 650)
  }
}
function rootDragOver(event) { const allowed = draggedKey.value && validMove(nodeMap.value.get(draggedKey.value), ''); if (event.dataTransfer) event.dataTransfer.dropEffect = allowed ? 'move' : 'none'; dropTargetKey.value = allowed ? '' : null }
async function finishDrop(parentKey) { const node = nodeMap.value.get(draggedKey.value); endTreeDrag(); if (!node) return; try { await moveEntry(node, parentKey) } catch { /* Request errors already surface through the shared client. */ } }
function dropOnNode({ node }) { return finishDrop(dropParent(node)) }
function dropOnRoot() { return finishDrop('') }
function toggleFolder(key, value) { const next = new Set(expanded.value); value ? next.add(key) : next.delete(key); expanded.value = next }
function reveal(key) { const node = documentMap.value.get(key) || folderMap.value.get(key); if (!node) return; const next = new Set(expanded.value); let path = ''; for (const part of node.path.split('/').slice(0, -1)) { path = path ? `${path}/${part}` : part; next.add(folderKeysByPath.value.get(path) || `folder:${path}`) }; expanded.value = next; nextTick(() => treeScroll.value?.querySelector('[aria-selected="true"]')?.scrollIntoView({ block: 'nearest' })) }
async function refresh(force = false) {
  if (syncing.value || mutating.value) return
  const sequence = workspaceSequence
  syncing.value = true
  try {
    const data = force ? await knowledgeApi.sync() : await knowledgeApi.snapshot(!!detail.value)
    if (sequence !== workspaceSequence) return
    const changed = data.revision !== snapshot.value.revision
    if (changed) snapshot.value = data
    else snapshot.value.syncedAt = data.syncedAt
    error.value = ''; syncWarning.value = ''
    openedKeys.value = openedKeys.value.filter(key => documentMap.value.has(key))
    if (!documentMap.value.has(activeKey.value)) { ElMessage.info('文档已移除，已返回总索引'); await router.replace('/knowledge'); return }
    if (!openedKeys.value.includes(activeKey.value)) openedKeys.value.push(activeKey.value)
    if (changed && !editing.value) await loadDocument()
    if (expanded.value.size === 0 && !detail.value) expandInitial()
    if (query.value.trim() && changed) search(query.value)
  } catch (e) { syncWarning.value = e.message || '请确认后端服务已启动。'; if (!detail.value) error.value = syncWarning.value }
  finally { syncing.value = false; loading.value = false }
}
function expandInitial() { function visit(nodes, depth) { nodes.forEach(n => { if (n.folder && depth < 4) { expanded.value.add(n.key); visit(n.children, depth + 1) } }) }; visit(tree.value, 0); expanded.value = new Set(expanded.value) }
async function loadDocument() {
  const key = activeKey.value, sequence = ++documentSequence
  loading.value = true
  try { const result = await knowledgeApi.document(key); if (sequence !== documentSequence || key !== activeKey.value) return; detail.value = result; editing.value = false; reveal(key); await nextTick(); tabStrip.value?.querySelector('.vault-tab-wrap.selected')?.scrollIntoView({ block: 'nearest', inline: 'nearest' }); if (documentScroll.value) documentScroll.value.scrollTop = 0 }
  finally { if (sequence === documentSequence) loading.value = false }
}
async function allowDiscard() {
  if (!dirty.value) return true
  try { await ElMessageBox.confirm('当前 Markdown 有未保存的修改，是否放弃这些修改？', '离开编辑', { confirmButtonText: '放弃修改', cancelButtonText: '继续编辑', type: 'warning' }); return true } catch { return false }
}
async function openDocument(key, record = true) {
  if (!(await allowDiscard())) return false
  editing.value = false; mode.value = 'read'
  treeSelection.value = key
  if (record && documentHistory.value[historyIndex.value] !== key) { documentHistory.value = [...documentHistory.value.slice(0, historyIndex.value + 1), key].slice(-100); historyIndex.value = documentHistory.value.length - 1 }
  if (!openedKeys.value.includes(key)) openedKeys.value.push(key)
  if (openedKeys.value.length > 12) openedKeys.value.shift()
  remember()
  if (window.innerWidth < 800) sidebarOpen.value = false
  if (activeKey.value !== key || route.query.view) await router.push(`/knowledge/${key}`)
  return true
}
async function navigateHistory(offset) { const target = historyIndex.value + offset; if (target < 0 || target >= documentHistory.value.length) return; if (await openDocument(documentHistory.value[target], false)) historyIndex.value = target }
async function closeTab(key) {
  const showingGraph = mode.value === 'graph'
  if (key === activeKey.value && !(await allowDiscard())) return
  const index = openedKeys.value.indexOf(key)
  openedKeys.value = openedKeys.value.filter(k => k !== key)
  if (key === activeKey.value) { editing.value = false; await openDocument(openedKeys.value[Math.max(0, index - 1)] || 'index'); if (showingGraph) mode.value = 'graph' }
  remember()
}
async function changeMode(value) { if (!(await allowDiscard())) return; editing.value = false; mode.value = value; if (value === 'graph') { graphTabOpen.value = true; await nextTick(); tabStrip.value?.querySelector('.graph-tab')?.scrollIntoView({ block: 'nearest', inline: 'nearest' }) } }
function closeGraphTab() { graphTabOpen.value = false; if (mode.value === 'graph') mode.value = 'read' }
function vaultCommand(command) { if (command === 'index') openDocument('index'); else if (command === 'sync') refresh(true); else if (command === 'export') downloadVault() }
function documentCommand(command) { if (command === 'rename') showRename(nodeMap.value.get(activeKey.value)); else if (command === 'move') showMove(nodeMap.value.get(activeKey.value)); else if (command === 'copy') copyMarkdown(); else if (command === 'download') downloadDocument(); else if (command === 'graph') { localGraph.value = detail.value?.document.kind !== 'index'; changeMode('graph') } }
function beginEdit(force = false) { if (!detail.value?.document.editable || mutating.value && force !== true) return; Object.assign(editForm, { name: detail.value.document.title, description: detail.value.document.description || '', tags: detail.value.document.tags.join(', '), content: detail.value.editableContent }); editVersion.value = detail.value.version; saveConflict.value = false; editing.value = true }
async function copyDraft() { try { await navigator.clipboard.writeText(editForm.content); ElMessage.success('已复制当前未保存的正文') } catch { ElMessage.warning('复制未成功，请在编辑器内选择正文复制') } }
async function reloadEditor() { if (await allowDiscard()) { editing.value = false; await loadDocument(); beginEdit() } }
async function cancelEdit() { if (await allowDiscard()) editing.value = false }
async function saveEdit() {
  if (!editForm.name.trim() || detail.value.document.kind === 'skill' && !editForm.content.trim()) { ElMessage.warning('请填写文档名称；Skill 正文不能为空'); return }
  if (saving.value || mutating.value) return
  saving.value = true; mutating.value = true; ++workspaceSequence
  try { const result = await knowledgeApi.updateDocument(activeKey.value, { name: editForm.name.trim(), description: editForm.description, tags: [...new Set(editForm.tags.split(/[,，]/).map(t => t.trim()).filter(Boolean))], content: editForm.content, version: editVersion.value }); editing.value = false; mode.value = 'read'; await acceptMutation(result); ElMessage.success('已保存，Markdown 与索引已同步') }
  catch (e) { saveConflict.value = !!e.message?.includes('已被其他操作更新') }
  finally { saving.value = false; mutating.value = false }
}
async function search(value) { const sequence = ++searchSequence; if (!value.trim()) { searchResults.value = []; searching.value = false; return }; searching.value = true; try { const results = await knowledgeApi.search(value.trim()); if (sequence === searchSequence) searchResults.value = results } catch { if (sequence === searchSequence) searchResults.value = [] } finally { if (sequence === searchSequence) searching.value = false } }
function searchForTag(tag) { query.value = tag; focusSearch() }
function focusSearch() { sidebarOpen.value = true; sidebarPane.value = 'search'; nextTick(() => searchInput.value?.focus()) }
async function copyMarkdown() { try { await navigator.clipboard.writeText(detail.value.markdown); ElMessage.success('已复制完整 Markdown') } catch { ElMessage.warning('浏览器未允许复制，请在源码视图中选择文本，或下载 .md 文件') } }
function downloadDocument() { window.open(knowledgeApi.documentExportUrl(activeKey.value), '_blank', 'noopener') }
function downloadVault() { window.open(knowledgeApi.exportUrl, '_blank', 'noopener') }
function startCompose(scope) { composeDialog.value.open({ scope, ...(scope === 'fusion' ? { videoScope: 'selected' } : {}) }) }
function composeCurrent() { composeDialog.value.open({ scope: 'fusion', videoScope: 'selected', skillIds: [detail.value.document.skillId] }) }
async function createFromCurrent() { const result = await skillApi.detail(detail.value.document.skillId); createDialog.value.open(result.skill) }
async function removeCurrent() { try { await ElMessageBox.confirm(`删除「${detail.value.document.title}」及其创作记录？已生成的下游 Skill 会保留。`, '删除文档', { confirmButtonText: '删除', cancelButtonText: '取消', type: 'warning' }) } catch { return }; await skillApi.remove([detail.value.document.skillId]); await refresh(true); ElMessage.success('文档已删除，索引已更新') }
function formatDate(value) { return value?.slice(0, 16) }
async function scrollToHeading(id) { if (mode.value !== 'read' || editing.value) { if (!(await allowDiscard())) return; editing.value = false; mode.value = 'read'; await nextTick() }; documentScroll.value?.querySelector(`[id="${CSS.escape(id)}"]`)?.scrollIntoView({ behavior: 'smooth', block: 'start' }) }
function handleMarkdownClick(event) { const link = event.target.closest('a'); if (!link || event.ctrlKey || event.metaKey || event.shiftKey) return; const key = link.dataset.documentKey; if (key) { event.preventDefault(); openDocument(key) } else if (link.getAttribute('href')?.startsWith('#')) { event.preventDefault(); scrollToHeading(decodeURIComponent(link.getAttribute('href').slice(1))) } }
function insertTab(event) { const field = event.target, start = field.selectionStart, end = field.selectionEnd; editForm.content = editForm.content.slice(0, start) + '  ' + editForm.content.slice(end); nextTick(() => { field.selectionStart = field.selectionEnd = start + 2 }) }
function startResize(event) { const start = event.clientX, previous = sidebarWidth.value; const move = e => { sidebarWidth.value = Math.min(420, Math.max(220, previous + e.clientX - start)) }; const stop = () => { window.removeEventListener('pointermove', move); window.removeEventListener('pointerup', stop); remember(); resizeCleanup = null }; resizeCleanup = stop; window.addEventListener('pointermove', move); window.addEventListener('pointerup', stop) }
function keyboard(event) { if (event.key === 'Escape') closeContext(); if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 'n' && !entryDialog.visible && !moveDialog.visible) { event.preventDefault(); showCreate(event.shiftKey ? 'folder' : 'note') }; if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 'k') { event.preventDefault(); focusSearch() }; if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 's' && editing.value) { event.preventDefault(); if (!saving.value) saveEdit() } }
function beforeUnload(event) { if (dirty.value) { event.preventDefault(); event.returnValue = '' } }
onBeforeRouteLeave(allowDiscard)
onBeforeRouteUpdate((to, from) => to.params.documentId !== from.params.documentId || to.query.view !== from.query.view ? allowDiscard() : true)
watch(() => route.params.documentId, () => { treeSelection.value = activeKey.value; if (documents.value.length) { if (!openedKeys.value.includes(activeKey.value)) openedKeys.value.push(activeKey.value); mode.value = route.query.view === 'graph' ? 'graph' : 'read'; if (mode.value === 'graph') graphTabOpen.value = true; loadDocument() } })
watch(() => route.query.view, value => { if (value === 'graph') { editing.value = false; mode.value = 'graph'; graphTabOpen.value = true } else if (mode.value === 'graph') mode.value = 'read' })
watch(query, value => { clearTimeout(searchTimer); ++searchSequence; searching.value = !!value.trim(); if (!value.trim()) searchResults.value = []; searchTimer = setTimeout(() => search(value), 220) })
watch(sidebarWidth, remember)
onMounted(async () => { expandInitial(); await refresh(); if (!detail.value && !error.value) await loadDocument(); expandInitial(); reveal(activeKey.value); timer = setInterval(() => refresh(), 15000); window.addEventListener('keydown', keyboard); window.addEventListener('beforeunload', beforeUnload); window.addEventListener('pointerdown', closeContextOutside) })
onBeforeUnmount(() => { clearInterval(timer); clearTimeout(searchTimer); endTreeDrag(); ++documentSequence; ++searchSequence; resizeCleanup?.(); window.removeEventListener('keydown', keyboard); window.removeEventListener('beforeunload', beforeUnload); window.removeEventListener('pointerdown', closeContextOutside); remember() })
</script>

<style src="./knowledge.css" />
