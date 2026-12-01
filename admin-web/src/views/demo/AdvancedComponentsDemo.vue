<script setup lang="ts">
/**
 * 图标、图库与富文本组件的组合表单演示。
 * 提交通过校验后只显示提示并输出表单到控制台，没有业务保存接口。
 */
import '@/styles/functional-pages.scss'
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import IconPicker from '@/components/IconSelector/IconPicker.vue'
import RichEditor from '@/components/RichEditor/index.vue'
import ImagePicker from '@/components/ImagePicker/index.vue'

interface AdvancedFormData {
  title: string
  category: string
  icon: string
  cover: string
  gallery: string[]
  content: string
  status: string
  isRecommend: boolean
}

const formRef = ref<FormInstance | null>(null)

const formData = ref<AdvancedFormData>({
  title: '',
  category: '',
  icon: '',
  cover: '',
  gallery: [],
  content: '',
  status: 'draft',
  isRecommend: false
})

const rules: FormRules = {
  title: [{ required: true, message: '请输入标题', trigger: 'blur' }],
  category: [{ required: true, message: '请选择分类', trigger: 'change' }],
  icon: [{ required: true, message: '请选择一个图标', trigger: 'change' }],
  cover: [{ required: true, message: '请选择封面图', trigger: 'change' }],
  content: [{ required: true, message: '请输入正文内容', trigger: 'change' }]
}

const handleSubmit = async (): Promise<void> => {
  if (!formRef.value) return
  await formRef.value.validate((valid, fields) => {
    if (valid) {
      ElMessage.success('提交成功！请在控制台查看表单数据')
      console.log('提交的表单数据:', formData.value)
    } else {
      ElMessage.error('表单校验失败，请检查必填项')
      console.log('校验失败:', fields)
    }
  })
}

// 重置已注册的表单字段；子组件内容通过各自的 v-model 跟随父表单值变化。
const handleReset = (): void => {
  if (!formRef.value) return
  formRef.value.resetFields()
}
</script>

<template>
  <div data-functional-page="AdvancedComponentsDemo" class="advanced-form-demo">
    <el-card shadow="never" class="page-card">
      <template #header>
        <div class="card-header">
          <span>内容发布 (高级组件示例)</span>
          <span class="subtitle">此示例结合 Element Plus 表单，展示新封装的高级组件在真实业务中的应用。</span>
        </div>
      </template>

      <el-form 
        ref="formRef" 
        :model="formData" 
        :rules="rules" 
        label-width="100px" 
        class="custom-form"
      >
        <el-row :gutter="24">
          <el-col :span="16">
            <!-- 基础输入 -->
            <el-form-item label="标题" prop="title">
              <el-input v-model="formData.title" placeholder="请输入内容标题" clearable />
            </el-form-item>

            <el-form-item label="分类" prop="category">
              <el-select v-model="formData.category" placeholder="请选择内容分类" style="width: 100%;">
                <el-option label="技术文章" value="tech" />
                <el-option label="生活随笔" value="life" />
                <el-option label="新闻动态" value="news" />
              </el-select>
            </el-form-item>

            <!-- 图标选择器组件 -->
            <el-form-item label="分类图标" prop="icon">
              <IconPicker v-model="formData.icon" placeholder="请为分类选择一个图标" />
            </el-form-item>
            
            <el-form-item label="内容状态" prop="status">
              <el-radio-group v-model="formData.status">
                <el-radio label="draft">草稿</el-radio>
                <el-radio label="published">已发布</el-radio>
                <el-radio label="archived">归档</el-radio>
              </el-radio-group>
            </el-form-item>

            <el-form-item label="设为推荐" prop="isRecommend">
              <el-switch v-model="formData.isRecommend" />
            </el-form-item>
          </el-col>
          
          <el-col :span="8">
            <!-- 单图选择器组件 -->
            <el-form-item label="封面图" prop="cover" class="is-required">
              <div style="width: 100%;">
                <ImagePicker v-model="formData.cover" mode="single" />
                <div class="form-tip">建议尺寸: 800x600，大小不超过 2MB</div>
              </div>
            </el-form-item>
          </el-col>
        </el-row>

        <!-- 多图选择器组件 -->
        <el-form-item label="内容图集" prop="gallery">
          <div style="width: 100%;">
            <ImagePicker v-model="formData.gallery" mode="multiple" :limit="6" />
            <div class="form-tip">最多可选择 6 张图片，用于内容轮播展示</div>
          </div>
        </el-form-item>

        <!-- 富文本编辑器组件 -->
        <el-form-item label="正文内容" prop="content">
          <div style="width: 100%; line-height: 1.5;">
            <RichEditor v-model="formData.content" :height="400" placeholder="请输入图文并茂的正文内容..." />
          </div>
        </el-form-item>

        <el-form-item>
          <el-button type="primary" @click="handleSubmit">提交发布</el-button>
          <el-button @click="handleReset">重置表单</el-button>
        </el-form-item>
      </el-form>
    </el-card>
  </div>
</template>

<style scoped>
.advanced-form-demo {
  max-width: 1000px;
  margin: 0 auto;
}

.page-card {
  border-radius: 8px;
}

.card-header {
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: 16px;
  font-weight: 600;
}

.subtitle {
  font-size: 13px;
  font-weight: normal;
  color: var(--muted);
}

.form-tip {
  font-size: 12px;
  color: var(--muted);
  margin-top: 6px;
  line-height: 1.4;
}

.custom-form {
  margin-top: 10px;
}
</style>
