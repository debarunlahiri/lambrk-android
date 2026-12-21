package com.lambrk.android.ui.components

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorNode
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Regular
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Reply as SReply
import compose.icons.fontawesomeicons.solid.Share as SShare
import compose.icons.fontawesomeicons.regular.Bell as RBell
import compose.icons.fontawesomeicons.regular.Bookmark as RBookmark
import compose.icons.fontawesomeicons.regular.CalendarAlt as RCalendarAlt
import compose.icons.fontawesomeicons.regular.Clock as RClock
import compose.icons.fontawesomeicons.regular.Comment as RComment
import compose.icons.fontawesomeicons.regular.CommentDots as RCommentDots
import compose.icons.fontawesomeicons.regular.Compass as RCompass
import compose.icons.fontawesomeicons.regular.Copy as RCopy
import compose.icons.fontawesomeicons.regular.Edit as REdit
import compose.icons.fontawesomeicons.regular.Eye as REye
import compose.icons.fontawesomeicons.regular.EyeSlash as REyeSlash
import compose.icons.fontawesomeicons.regular.FileImage as RFileImage
import compose.icons.fontawesomeicons.regular.Folder as RFolder
import compose.icons.fontawesomeicons.regular.Heart as RHeart
import compose.icons.fontawesomeicons.regular.Image as RImage
import compose.icons.fontawesomeicons.regular.Images as RImages
import compose.icons.fontawesomeicons.regular.PaperPlane as RPaperPlane
import compose.icons.fontawesomeicons.regular.PlayCircle as RPlayCircle
import compose.icons.fontawesomeicons.regular.ThumbsDown as RThumbsDown
import compose.icons.fontawesomeicons.regular.ThumbsUp as RThumbsUp
import compose.icons.fontawesomeicons.regular.TrashAlt as RTrashAlt
import compose.icons.fontawesomeicons.regular.User as RUser
import compose.icons.fontawesomeicons.solid.ArrowLeft as SArrowLeft
import compose.icons.fontawesomeicons.solid.ArrowRight as SArrowRight
import compose.icons.fontawesomeicons.solid.Bars as SBars
import compose.icons.fontawesomeicons.solid.Bell as SBell
import compose.icons.fontawesomeicons.solid.Bookmark as SBookmark
import compose.icons.fontawesomeicons.solid.Bolt as SBolt
import compose.icons.fontawesomeicons.solid.Camera as SCamera
import compose.icons.fontawesomeicons.solid.ChartLine as SChartLine
import compose.icons.fontawesomeicons.solid.Check as SCheck
import compose.icons.fontawesomeicons.solid.CheckCircle as SCheckCircle
import compose.icons.fontawesomeicons.solid.CheckDouble as SCheckDouble
import compose.icons.fontawesomeicons.solid.ChevronDown as SChevronDown
import compose.icons.fontawesomeicons.solid.ChevronRight as SChevronRight
import compose.icons.fontawesomeicons.solid.CloudUploadAlt as SCloudUploadAlt
import compose.icons.fontawesomeicons.solid.Cog as SCog
import compose.icons.fontawesomeicons.solid.Compass as SCompass
import compose.icons.fontawesomeicons.solid.CommentDots as SCommentDots
import compose.icons.fontawesomeicons.solid.EllipsisH as SEllipsisH
import compose.icons.fontawesomeicons.solid.EllipsisV as SEllipsisV
import compose.icons.fontawesomeicons.solid.ExchangeAlt as SExchangeAlt
import compose.icons.fontawesomeicons.solid.Film as SFilm
import compose.icons.fontawesomeicons.solid.Fire as SFire
import compose.icons.fontawesomeicons.solid.GlobeAmericas as SGlobeAmericas
import compose.icons.fontawesomeicons.solid.Hashtag as SHashtag
import compose.icons.fontawesomeicons.solid.Heart as SHeart
import compose.icons.fontawesomeicons.solid.History as SHistory
import compose.icons.fontawesomeicons.solid.Home as SHome
import compose.icons.fontawesomeicons.solid.Inbox as SInbox
import compose.icons.fontawesomeicons.solid.Key as SKey
import compose.icons.fontawesomeicons.solid.Link as SLink
import compose.icons.fontawesomeicons.solid.List as SList
import compose.icons.fontawesomeicons.solid.Lock as SLock
import compose.icons.fontawesomeicons.solid.Magic as SMagic
import compose.icons.fontawesomeicons.solid.MapMarkerAlt as SMapMarkerAlt
import compose.icons.fontawesomeicons.solid.Palette as SPalette
import compose.icons.fontawesomeicons.solid.PaperPlane as SPaperPlane
import compose.icons.fontawesomeicons.solid.Pause as SPause
import compose.icons.fontawesomeicons.solid.Pen as SPen
import compose.icons.fontawesomeicons.solid.PhotoVideo as SPhotoVideo
import compose.icons.fontawesomeicons.solid.Play as SPlay
import compose.icons.fontawesomeicons.solid.PlayCircle as SPlayCircle
import compose.icons.fontawesomeicons.solid.Download as SDownload
import compose.icons.fontawesomeicons.solid.Minus as SMinus
import compose.icons.fontawesomeicons.solid.Crosshairs as SCrosshairs
import compose.icons.fontawesomeicons.solid.Plus as SPlus
import compose.icons.fontawesomeicons.solid.Redo as SRedo
import compose.icons.fontawesomeicons.solid.Search as SSearch
import compose.icons.fontawesomeicons.solid.ShareAlt as SShareAlt
import compose.icons.fontawesomeicons.solid.ShieldAlt as SShieldAlt
import compose.icons.fontawesomeicons.solid.SignInAlt as SSignInAlt
import compose.icons.fontawesomeicons.solid.SignOutAlt as SSignOutAlt
import compose.icons.fontawesomeicons.solid.SyncAlt as SSyncAlt
import compose.icons.fontawesomeicons.solid.Th as STh
import compose.icons.fontawesomeicons.solid.ThumbsDown as SThumbsDown
import compose.icons.fontawesomeicons.solid.ThumbsUp as SThumbsUp
import compose.icons.fontawesomeicons.solid.Times as STimes
import compose.icons.fontawesomeicons.solid.TrashAlt as STrashAlt
import compose.icons.fontawesomeicons.solid.Undo as SUndo
import compose.icons.fontawesomeicons.solid.User as SUser
import compose.icons.fontawesomeicons.solid.UserFriends as SUserFriends
import compose.icons.fontawesomeicons.solid.UserPlus as SUserPlus
import compose.icons.fontawesomeicons.solid.Users as SUsers
import compose.icons.fontawesomeicons.solid.VolumeMute as SVolumeMute
import compose.icons.fontawesomeicons.solid.VolumeUp as SVolumeUp

/**
 * Font Awesome 5 icons (br.com.devsrsouza.compose.icons:font-awesome) used across the app.
 * Short names hide the Regular/Solid packages that share icon names (Regular = outline, Solid = filled).
 * Every icon is rescaled to a 20 dp tall default size, so an unsized `Icon(Fa.X, …)` matches
 * Material icon sizing instead of the glyph's huge built-in size.
 */
object Fa {
    val ThumbsUp: ImageVector by lazy { FontAwesomeIcons.Regular.RThumbsUp.sized() }
    val ThumbsUpSolid: ImageVector by lazy { FontAwesomeIcons.Solid.SThumbsUp.sized() }
    val ThumbsDown: ImageVector by lazy { FontAwesomeIcons.Regular.RThumbsDown.sized() }
    val ThumbsDownSolid: ImageVector by lazy { FontAwesomeIcons.Solid.SThumbsDown.sized() }
    val Comment: ImageVector by lazy { FontAwesomeIcons.Regular.RComment.sized() }
    val Share: ImageVector by lazy { FontAwesomeIcons.Regular.RPaperPlane.sized() }
    val Bookmark: ImageVector by lazy { FontAwesomeIcons.Regular.RBookmark.sized() }
    val BookmarkSolid: ImageVector by lazy { FontAwesomeIcons.Solid.SBookmark.sized() }
    val More: ImageVector by lazy { FontAwesomeIcons.Solid.SEllipsisV.sized() }
    val MoreHoriz: ImageVector by lazy { FontAwesomeIcons.Solid.SEllipsisH.sized() }
    val Heart: ImageVector by lazy { FontAwesomeIcons.Solid.SHeart.sized() }
    val HeartOutline: ImageVector by lazy { FontAwesomeIcons.Regular.RHeart.sized() }
    val Play: ImageVector by lazy { FontAwesomeIcons.Solid.SPlay.sized() }
    val Pause: ImageVector by lazy { FontAwesomeIcons.Solid.SPause.sized() }
    val Rewind: ImageVector by lazy { FontAwesomeIcons.Solid.SUndo.sized() }
    val Forward: ImageVector by lazy { FontAwesomeIcons.Solid.SRedo.sized() }
    val VolumeOff: ImageVector by lazy { FontAwesomeIcons.Solid.SVolumeMute.sized() }
    val VolumeOn: ImageVector by lazy { FontAwesomeIcons.Solid.SVolumeUp.sized() }
    val Bolt: ImageVector by lazy { FontAwesomeIcons.Solid.SBolt.sized() }
    val Camera: ImageVector by lazy { FontAwesomeIcons.Solid.SCamera.sized() }
    val ChevronDown: ImageVector by lazy { FontAwesomeIcons.Solid.SChevronDown.sized() }
    val ChevronRight: ImageVector by lazy { FontAwesomeIcons.Solid.SChevronRight.sized() }
    val Back: ImageVector by lazy { FontAwesomeIcons.Solid.SArrowLeft.sized() }
    val ArrowRight: ImageVector by lazy { FontAwesomeIcons.Solid.SArrowRight.sized() }
    val Close: ImageVector by lazy { FontAwesomeIcons.Solid.STimes.sized() }
    val Search: ImageVector by lazy { FontAwesomeIcons.Solid.SSearch.sized() }
    val PlayCircle: ImageVector by lazy { FontAwesomeIcons.Regular.RPlayCircle.sized() }
    val PlayCircleSolid: ImageVector by lazy { FontAwesomeIcons.Solid.SPlayCircle.sized() }
    val Video: ImageVector by lazy { FontAwesomeIcons.Solid.SFilm.sized() }
    val Trash: ImageVector by lazy { FontAwesomeIcons.Regular.RTrashAlt.sized() }
    val TrashSolid: ImageVector by lazy { FontAwesomeIcons.Solid.STrashAlt.sized() }
    val Fire: ImageVector by lazy { FontAwesomeIcons.Solid.SFire.sized() }
    val SignIn: ImageVector by lazy { FontAwesomeIcons.Solid.SSignInAlt.sized() }
    val SignOut: ImageVector by lazy { FontAwesomeIcons.Solid.SSignOutAlt.sized() }
    val Send: ImageVector by lazy { FontAwesomeIcons.Solid.SPaperPlane.sized() }
    val VideoLibrary: ImageVector by lazy { FontAwesomeIcons.Solid.SPhotoVideo.sized() }
    val Hashtag: ImageVector by lazy { FontAwesomeIcons.Solid.SHashtag.sized() }
    val ShareAlt: ImageVector by lazy { FontAwesomeIcons.Solid.SShareAlt.sized() }
    val Globe: ImageVector by lazy { FontAwesomeIcons.Solid.SGlobeAmericas.sized() }
    val UserPlus: ImageVector by lazy { FontAwesomeIcons.Solid.SUserPlus.sized() }
    val User: ImageVector by lazy { FontAwesomeIcons.Regular.RUser.sized() }
    val UserSolid: ImageVector by lazy { FontAwesomeIcons.Solid.SUser.sized() }
    val Bell: ImageVector by lazy { FontAwesomeIcons.Regular.RBell.sized() }
    val BellSolid: ImageVector by lazy { FontAwesomeIcons.Solid.SBell.sized() }
    val Menu: ImageVector by lazy { FontAwesomeIcons.Solid.SBars.sized() }
    val Folder: ImageVector by lazy { FontAwesomeIcons.Regular.RFolder.sized() }
    val Sparkle: ImageVector by lazy { FontAwesomeIcons.Solid.SMagic.sized() }
    val Download: ImageVector by lazy { FontAwesomeIcons.Solid.SDownload.sized() }
    val Plus: ImageVector by lazy { FontAwesomeIcons.Solid.SPlus.sized() }
    val Minus: ImageVector by lazy { FontAwesomeIcons.Solid.SMinus.sized() }
    val Crosshairs: ImageVector by lazy { FontAwesomeIcons.Solid.SCrosshairs.sized() }
    val Message: ImageVector by lazy { FontAwesomeIcons.Regular.RCommentDots.sized() }
    val MessageSolid: ImageVector by lazy { FontAwesomeIcons.Solid.SCommentDots.sized() }
    val Upload: ImageVector by lazy { FontAwesomeIcons.Solid.SCloudUploadAlt.sized() }
    val Swap: ImageVector by lazy { FontAwesomeIcons.Solid.SExchangeAlt.sized() }
    val Shield: ImageVector by lazy { FontAwesomeIcons.Solid.SShieldAlt.sized() }
    val Settings: ImageVector by lazy { FontAwesomeIcons.Solid.SCog.sized() }
    val Refresh: ImageVector by lazy { FontAwesomeIcons.Solid.SSyncAlt.sized() }
    val MapPin: ImageVector by lazy { FontAwesomeIcons.Solid.SMapMarkerAlt.sized() }
    val Palette: ImageVector by lazy { FontAwesomeIcons.Solid.SPalette.sized() }
    val Lock: ImageVector by lazy { FontAwesomeIcons.Solid.SLock.sized() }
    val Link: ImageVector by lazy { FontAwesomeIcons.Solid.SLink.sized() }
    val Key: ImageVector by lazy { FontAwesomeIcons.Solid.SKey.sized() }
    val Image: ImageVector by lazy { FontAwesomeIcons.Regular.RImage.sized() }
    val Images: ImageVector by lazy { FontAwesomeIcons.Regular.RImages.sized() }
    val FileImage: ImageVector by lazy { FontAwesomeIcons.Regular.RFileImage.sized() }
    val Home: ImageVector by lazy { FontAwesomeIcons.Solid.SHome.sized() }
    val History: ImageVector by lazy { FontAwesomeIcons.Solid.SHistory.sized() }
    val Users: ImageVector by lazy { FontAwesomeIcons.Solid.SUsers.sized() }
    val UserFriends: ImageVector by lazy { FontAwesomeIcons.Solid.SUserFriends.sized() }
    val Grid: ImageVector by lazy { FontAwesomeIcons.Solid.STh.sized() }
    val Compass: ImageVector by lazy { FontAwesomeIcons.Regular.RCompass.sized() }
    val CompassSolid: ImageVector by lazy { FontAwesomeIcons.Solid.SCompass.sized() }
    val Edit: ImageVector by lazy { FontAwesomeIcons.Regular.REdit.sized() }
    val Pen: ImageVector by lazy { FontAwesomeIcons.Solid.SPen.sized() }
    val Reply: ImageVector by lazy { FontAwesomeIcons.Solid.SReply.sized() }
    val ForwardArrow: ImageVector by lazy { FontAwesomeIcons.Solid.SShare.sized() }
    val CheckDouble: ImageVector by lazy { FontAwesomeIcons.Solid.SCheckDouble.sized() }
    val Copy: ImageVector by lazy { FontAwesomeIcons.Regular.RCopy.sized() }
    val Calendar: ImageVector by lazy { FontAwesomeIcons.Regular.RCalendarAlt.sized() }
    val Eye: ImageVector by lazy { FontAwesomeIcons.Regular.REye.sized() }
    val EyeSlash: ImageVector by lazy { FontAwesomeIcons.Regular.REyeSlash.sized() }
    val Verified: ImageVector by lazy { FontAwesomeIcons.Solid.SCheckCircle.sized() }
    val TrendingUp: ImageVector by lazy { FontAwesomeIcons.Solid.SChartLine.sized() }
    val Check: ImageVector by lazy { FontAwesomeIcons.Solid.SCheck.sized() }
    val Clock: ImageVector by lazy { FontAwesomeIcons.Regular.RClock.sized() }
    val List: ImageVector by lazy { FontAwesomeIcons.Solid.SList.sized() }
    val Inbox: ImageVector by lazy { FontAwesomeIcons.Solid.SInbox.sized() }
}

private val FaHeight: Dp = 20.dp

/** Copies the vector with a [height]-tall default size; the viewport (drawing) is untouched. */
private fun ImageVector.sized(height: Dp = FaHeight): ImageVector {
    val scale = height.value / defaultHeight.value
    return ImageVector.Builder(
        name = name,
        defaultWidth = (defaultWidth.value * scale).dp,
        defaultHeight = height,
        viewportWidth = viewportWidth,
        viewportHeight = viewportHeight,
        tintColor = tintColor,
        tintBlendMode = tintBlendMode,
        autoMirror = autoMirror,
    ).apply { root.forEach { addNode(it) } }.build()
}

private fun ImageVector.Builder.addNode(node: VectorNode) {
    when (node) {
        is VectorGroup -> {
            addGroup(
                name = node.name,
                rotate = node.rotation,
                pivotX = node.pivotX,
                pivotY = node.pivotY,
                scaleX = node.scaleX,
                scaleY = node.scaleY,
                translationX = node.translationX,
                translationY = node.translationY,
                clipPathData = node.clipPathData,
            )
            node.forEach { addNode(it) }
            clearGroup()
        }

        is VectorPath -> addPath(
            pathData = node.pathData,
            pathFillType = node.pathFillType,
            name = node.name,
            fill = node.fill,
            fillAlpha = node.fillAlpha,
            stroke = node.stroke,
            strokeAlpha = node.strokeAlpha,
            strokeLineWidth = node.strokeLineWidth,
            strokeLineCap = node.strokeLineCap,
            strokeLineJoin = node.strokeLineJoin,
            strokeLineMiter = node.strokeLineMiter,
            trimPathStart = node.trimPathStart,
            trimPathEnd = node.trimPathEnd,
            trimPathOffset = node.trimPathOffset,
        )
    }
}
