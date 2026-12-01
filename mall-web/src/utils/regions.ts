/** Demo region options with stable codes accepted by the address API. */
export const DEMO_REGIONS = [
  {
    label: '湖北省 武汉市 洪山区',
    provinceCode: '420000',
    cityCode: '420100',
    districtCode: '420111',
  },
  {
    label: '湖北省 黄石市 黄石港区',
    provinceCode: '420000',
    cityCode: '420200',
    districtCode: '420202',
  },
  {
    label: '上海市 上海市 浦东新区',
    provinceCode: '310000',
    cityCode: '310100',
    districtCode: '310115',
  },
] as const

export type DemoRegion = (typeof DEMO_REGIONS)[number]

export function regionKey(codes: {
  provinceCode: string
  cityCode: string
  districtCode: string
}) {
  return `${codes.provinceCode}:${codes.cityCode}:${codes.districtCode}`
}

export function findDemoRegion(codes: {
  provinceCode: string
  cityCode: string
  districtCode: string
}): DemoRegion | undefined {
  const key = regionKey(codes)
  return DEMO_REGIONS.find((item) => regionKey(item) === key)
}

/** 只查询上方三个演示地区；未命中时显示原代码，不进行全国行政区划查询。 */
export function formatRegionLabel(codes: {
  provinceCode: string
  cityCode: string
  districtCode: string
}) {
  return findDemoRegion(codes)?.label ?? `${codes.provinceCode} ${codes.cityCode} ${codes.districtCode}`
}
