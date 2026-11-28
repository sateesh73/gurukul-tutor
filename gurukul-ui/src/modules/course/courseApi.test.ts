import { describe, expect, it, vi } from 'vitest'
import { apiClient } from '../../shared/api/apiClient'
import { courseApi } from './courseApi'

describe('courseApi', () => {
  it('calls course CRUD and filter endpoints', async () => {
    const getSpy = vi.spyOn(apiClient, 'get').mockResolvedValue([])
    const postSpy = vi.spyOn(apiClient, 'post').mockResolvedValue({})
    const patchSpy = vi.spyOn(apiClient, 'patch').mockResolvedValue({})
    const delSpy = vi.spyOn(apiClient, 'delete').mockResolvedValue(undefined)

    await courseApi.getCourses()
    expect(getSpy).toHaveBeenCalledWith('/api/v1/courses')

    await courseApi.getCourses({ subscriptionPackage: 'GOLD', batchId: 'b1' })
    expect(getSpy).toHaveBeenCalledWith(
      '/api/v1/courses?subscriptionPackage=GOLD&batchId=b1',
    )

    const createReq = { name: 'Physics 101', price: 49, subscriptionPackage: 'GOLD' as const }
    await courseApi.createCourse(createReq)
    expect(postSpy).toHaveBeenCalledWith('/api/v1/courses', createReq)

    await courseApi.updateCourseStatus('c1', 'PUBLISHED')
    expect(patchSpy).toHaveBeenCalledWith('/api/v1/courses/c1/status?status=PUBLISHED')

    await courseApi.deleteCourse('c1')
    expect(delSpy).toHaveBeenCalledWith('/api/v1/courses/c1')
  })

  it('calls lesson upload, lesson CRUD, and progress endpoints', async () => {
    const getSpy = vi.spyOn(apiClient, 'get').mockResolvedValue({})
    const postSpy = vi.spyOn(apiClient, 'post').mockResolvedValue({})
    const delSpy = vi.spyOn(apiClient, 'delete').mockResolvedValue(undefined)

    await courseApi.addLesson('c1', 'm1', {
      title: 'Intro',
      type: 'TEXT',
      durationMinutes: 10,
      preview: true,
      textContent: 'Welcome',
    })
    expect(postSpy).toHaveBeenCalledWith('/api/v1/courses/c1/modules/m1/lessons', {
      title: 'Intro',
      type: 'TEXT',
      durationMinutes: 10,
      preview: true,
      textContent: 'Welcome',
    })

    const file = new File(['video-bytes'], 'intro.mp4', { type: 'video/mp4' })
    await courseApi.uploadVideoLesson('c1', 'm1', {
      file,
      title: 'Video 1',
      durationMinutes: 12,
    })
    const [uploadUrl, uploadBody] = postSpy.mock.calls[1]
    expect(uploadUrl).toBe('/api/v1/courses/c1/modules/m1/lessons/upload')
    expect(uploadBody).toBeInstanceOf(FormData)
    expect((uploadBody as FormData).get('title')).toBe('Video 1')

    await courseApi.getLessonContent('c1', 'l1')
    expect(getSpy).toHaveBeenCalledWith('/api/v1/courses/c1/lessons/l1/content')

    await courseApi.completeLesson('c1', 'l1')
    expect(postSpy).toHaveBeenCalledWith('/api/v1/progress/courses/c1/lessons/l1/complete')

    await courseApi.getMyProgress()
    expect(getSpy).toHaveBeenCalledWith('/api/v1/progress/me')

    await courseApi.deleteLesson('c1', 'm1', 'l1')
    expect(delSpy).toHaveBeenCalledWith('/api/v1/courses/c1/modules/m1/lessons/l1')
  })
})
